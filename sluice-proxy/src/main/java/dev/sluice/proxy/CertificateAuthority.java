package dev.sluice.proxy;

import java.io.IOException;
import java.io.StringWriter;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

/** Root CA that signs per-host leaf certificates on demand. The root key never leaves this object unless exported. */
public final class CertificateAuthority {
    public record Leaf(PrivateKey key, X509Certificate cert, X509Certificate root) { }

    private static final String PASSWORD = "sluice";
    private final KeyPair rootKey;
    private final X509Certificate root;
    private final KeyPair leafKey;
    private final Map<String, Leaf> cache = new ConcurrentHashMap<>();

    private CertificateAuthority(KeyPair rootKey, X509Certificate root) {
        this.rootKey = rootKey;
        this.root = root;
        this.leafKey = newKey(2048);
    }

    public static CertificateAuthority generate(String commonName) {
        try {
            KeyPair kp = newKey(3072);
            X500Name name = new X500Name("CN=" + commonName + ",O=Sluice");
            long now = System.currentTimeMillis();
            var b = new JcaX509v3CertificateBuilder(name, new BigInteger(64, new SecureRandom()),
                new Date(now - 86_400_000L), new Date(now + 3650L * 86_400_000L), name, kp.getPublic());
            b.addExtension(Extension.basicConstraints, true, new BasicConstraints(true));
            b.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.keyCertSign | KeyUsage.cRLSign));
            b.addExtension(Extension.subjectKeyIdentifier, false,
                new JcaX509ExtensionUtils().createSubjectKeyIdentifier(kp.getPublic()));
            X509Certificate cert = new JcaX509CertificateConverter()
                .getCertificate(b.build(new JcaContentSignerBuilder("SHA256withRSA").build(kp.getPrivate())));
            return new CertificateAuthority(kp, cert);
        } catch (Exception e) { throw new IllegalStateException("CA generation failed", e); }
    }

    public X509Certificate rootCertificate() { return root; }

    /** Leaf for a DNS name or IP literal, cached per host. */
    public Leaf leafFor(String host) {
        return cache.computeIfAbsent(host, h -> {
            try {
                long now = System.currentTimeMillis();
                X500Name subject = new X500Name("CN=" + h);
                var b = new JcaX509v3CertificateBuilder(root, new BigInteger(64, new SecureRandom()),
                    new Date(now - 86_400_000L), new Date(now + 365L * 86_400_000L), subject, leafKey.getPublic());
                boolean ip = h.matches("[0-9.]+") || h.contains(":");
                b.addExtension(Extension.subjectAlternativeName, false,
                    new GeneralNames(new GeneralName(ip ? GeneralName.iPAddress : GeneralName.dNSName, h)));
                b.addExtension(Extension.basicConstraints, true, new BasicConstraints(false));
                b.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.digitalSignature | KeyUsage.keyEncipherment));
                b.addExtension(Extension.extendedKeyUsage, false, new ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth));
                X509Certificate c = new JcaX509CertificateConverter()
                    .getCertificate(b.build(new JcaContentSignerBuilder("SHA256withRSA").build(rootKey.getPrivate())));
                return new Leaf(leafKey.getPrivate(), c, root);
            } catch (Exception e) { throw new IllegalStateException("leaf generation failed for " + h, e); }
        });
    }

    public String rootPem() {
        try (StringWriter sw = new StringWriter(); JcaPEMWriter w = new JcaPEMWriter(sw)) {
            w.writeObject(root); w.flush();
            return sw.toString();
        } catch (IOException e) { throw new IllegalStateException(e); }
    }

    public byte[] rootDer() {
        try { return root.getEncoded(); } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    /** Stores root key and certificate in a PKCS#12 file readable only by the owner. */
    public void save(Path file) throws IOException {
        try {
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(null, null);
            ks.setKeyEntry("root", rootKey.getPrivate(), PASSWORD.toCharArray(), new java.security.cert.Certificate[] {root});
            Files.deleteIfExists(file);
            try {
                Files.createFile(file, java.nio.file.attribute.PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
            } catch (UnsupportedOperationException e) {
                Files.createFile(file);
            }
            try (var out = Files.newOutputStream(file)) { ks.store(out, PASSWORD.toCharArray()); }
        } catch (GeneralSecurityException e) { throw new IOException(e); }
    }

    public static CertificateAuthority load(Path file) throws IOException {
        try (var in = Files.newInputStream(file)) {
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(in, PASSWORD.toCharArray());
            PrivateKey pk = (PrivateKey) ks.getKey("root", PASSWORD.toCharArray());
            X509Certificate cert = (X509Certificate) ks.getCertificate("root");
            return new CertificateAuthority(new KeyPair(cert.getPublicKey(), pk), cert);
        } catch (GeneralSecurityException e) { throw new IOException(e); }
    }

    private static KeyPair newKey(int bits) {
        try {
            KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
            g.initialize(bits);
            return g.generateKeyPair();
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
}
