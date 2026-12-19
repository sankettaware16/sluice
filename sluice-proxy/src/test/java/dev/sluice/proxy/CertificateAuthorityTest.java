package dev.sluice.proxy;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.security.cert.X509Certificate;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CertificateAuthorityTest {
    @TempDir Path dir;

    @Test void leafChainsToRootWithSan() throws Exception {
        CertificateAuthority ca = CertificateAuthority.generate("Sluice Test CA");
        for (String host : new String[] {"example.test", "127.0.0.1"}) {
            X509Certificate leaf = ca.leafFor(host).cert();
            leaf.verify(ca.rootCertificate().getPublicKey());
            leaf.checkValidity();
            assertFalse(leaf.getSubjectAlternativeNames().isEmpty());
            assertEquals(-1, leaf.getBasicConstraints());
        }
        assertTrue(ca.rootCertificate().getBasicConstraints() >= 0);
        assertSame(ca.leafFor("example.test"), ca.leafFor("example.test"));
        assertTrue(ca.rootPem().startsWith("-----BEGIN CERTIFICATE-----"));
    }

    @Test void saveLoadKeepsIdentityAndRestrictsPermissions() throws Exception {
        CertificateAuthority ca = CertificateAuthority.generate("Sluice Test CA");
        Path f = dir.resolve("ca.p12");
        ca.save(f);
        assertEquals(Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE), Files.getPosixFilePermissions(f));
        CertificateAuthority again = CertificateAuthority.load(f);
        assertEquals(ca.rootCertificate(), again.rootCertificate());
        again.leafFor("h.test").cert().verify(ca.rootCertificate().getPublicKey());
    }
}
