package dev.sluice.app;

import static org.junit.jupiter.api.Assertions.*;
import dev.sluice.app.collab.CollaboratorServer;
import org.junit.jupiter.api.Test;

class CollaboratorServerTest {
    @Test void dnsQueryExtractionWorksForSimpleQueries() {
        // Build a minimal DNS query for "test.example.com"
        byte[] query = new byte[512];
        // Header (12 bytes): ID=0x1234, standard query
        query[0] = 0x12; query[1] = 0x34;
        // Flags: standard query
        query[2] = 0x01; query[3] = 0x00;
        // QDCOUNT=1
        query[4] = 0; query[5] = 1;
        // ANCOUNT=NSCOUNT=ARCOUNT=0
        // QNAME: 4test7example3com0
        int pos = 12;
        query[pos++] = 4; query[pos++] = 't'; query[pos++] = 'e'; query[pos++] = 's'; query[pos++] = 't';
        query[pos++] = 7; query[pos++] = 'e'; query[pos++] = 'x'; query[pos++] = 'a'; query[pos++] = 'm';
        query[pos++] = 'p'; query[pos++] = 'l'; query[pos++] = 'e';
        query[pos++] = 3; query[pos++] = 'c'; query[pos++] = 'o'; query[pos++] = 'm';
        query[pos++] = 0;

        String name = CollaboratorServer.extractDnsQuery(query, pos);
        assertEquals("test.example.com", name);
    }

    @Test void dnsResponseContainsAnswer() {
        byte[] query = new byte[30];
        query[0] = 0x12; query[1] = 0x34;
        query[2] = 0x01; query[3] = 0x00;
        query[4] = 0; query[5] = 1;
        int pos = 12;
        query[pos++] = 4; query[pos++] = 't'; query[pos++] = 'e'; query[pos++] = 's'; query[pos++] = 't';
        query[pos++] = 0;
        query[pos++] = 0; query[pos++] = 1; // QTYPE A
        query[pos++] = 0; query[pos++] = 1; // QCLASS IN
        byte[] resp = CollaboratorServer.buildDnsResponse(query, pos);
        assertTrue(resp.length > pos);
        // Check QR bit set
        assertEquals((byte) 0x84, resp[2]);
        // Check ANCOUNT = 1
        assertEquals(1, resp[7]);
    }

    @Test void generatePayloadContainsDomain() {
        CollaboratorServer server = new CollaboratorServer("collab.test", 18080, 15353);
        String payload = server.generatePayload();
        assertTrue(payload.endsWith(".collab.test"));
        assertTrue(payload.length() > 17); // 16 char ID + dot + domain
    }
}
