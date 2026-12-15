package vn.edu.hust.smarthome.pki;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class PkiCliTest {

    @TempDir
    Path tempDir;

    @Test
    void twoTierCaBootstrapAndNonceSigning_ProduceCompactDerAndValidChain() throws Exception {
        PkiCertificateGenerator generator = new PkiCertificateGenerator();

        Path rootDir = tempDir.resolve("root");
        Path interDir = tempDir.resolve("intermediate/factory-g1");
        Path nodeADir = tempDir.resolve("devices/node-a");

        var root = generator.initRootCa(rootDir, "Smarthome Test Root CA", 3650);
        assertEquals(1, root.certificate().getBasicConstraints());
        assertTrue(Files.exists(rootDir.resolve("root-ca.cert.pem")));
        assertTrue(Files.exists(rootDir.resolve("root-ca.key.pem")));

        var inter = generator.issueIntermediateCa(rootDir, interDir, "factory-g1", 1825);
        assertEquals(0, inter.certificate().getBasicConstraints());
        inter.certificate().verify(root.certificate().getPublicKey());

        var device = generator.issueDeviceCert(interDir, nodeADir, "node-a", "ENV_NODE_V1", 1095);
        X509Certificate deviceCert = device.certificate();
        assertEquals(-1, deviceCert.getBasicConstraints());
        deviceCert.verify(inter.certificate().getPublicKey());

        byte[] derBytes = Files.readAllBytes(nodeADir.resolve("device.cert.der"));
        assertTrue(derBytes.length < 800, "Expected compact ECDSA P-256 DER cert (<800 bytes), got " + derBytes.length);
        assertTrue(Files.exists(nodeADir.resolve("device-chain.cert.pem")));
        assertTrue(Files.exists(nodeADir.resolve("device_pki_provision.h")));
        assertTrue(Files.exists(nodeADir.resolve("qr_payload.json")));

        String nonce = "0123456789abcdef0123456789abcdef";
        String sigB64 = generator.signNonce(nodeADir.resolve("device.key.pem"), nonce);

        Signature verifier = Signature.getInstance("SHA256withECDSA");
        verifier.initVerify(deviceCert.getPublicKey());
        verifier.update(nonce.getBytes(StandardCharsets.UTF_8));
        assertTrue(verifier.verify(Base64.getDecoder().decode(sigB64)));
    }
}
