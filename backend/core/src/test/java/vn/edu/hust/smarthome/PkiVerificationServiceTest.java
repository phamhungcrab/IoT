package vn.edu.hust.smarthome;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.exception.ForbiddenException;
import vn.edu.hust.smarthome.service.pki.PkiVerificationService;

import java.security.KeyPair;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PkiVerificationServiceTest {

    private TestPkiFixtures.Hierarchy hierarchy;
    private PkiVerificationService service;

    @BeforeEach
    void setUp() {
        hierarchy = TestPkiFixtures.createHierarchy("Unit Test Root CA");
        service = new PkiVerificationService(new SmarthomeProperties(), new DefaultResourceLoader());
        service.configureTrustStore(hierarchy.root().certificate(), List.of(hierarchy.intermediateG1().certificate()));
    }

    @Test
    void verifyTwoTierPemChainAndPlainAndDerPopSignatures_Succeed() throws Exception {
        var bundle = hierarchy.issueDeviceG1("node-a", "ENV_NODE_V1");
        var verified = service.verifyDeviceCertificateChain(bundle.chainPem(), null);

        assertEquals("node-a", verified.serialNumber());
        assertEquals("ENV_NODE_V1", verified.modelCode());
        assertEquals(bundle.certSerialHex(), verified.certSerialNumber());
        assertEquals(hierarchy.intermediateG1().serialHex(), verified.issuerCertSerial());
        assertEquals(64, verified.sha256Fingerprint().length());

        String nonce = "9a8b7c6d5e4f3a2b1c0d9e8f7a6b5c4d9a8b7c6d5e4f3a2b1c0d9e8f7a6b5c4d";
        assertDoesNotThrow(() -> service.verifyProofOfPossession(
                verified.publicKey(), nonce, bundle.signNonceDerBase64(nonce)));
        assertDoesNotThrow(() -> service.verifyProofOfPossession(
                verified.publicKey(), nonce, bundle.signNoncePlain64Base64(nonce)));
    }

    @Test
    void verifySingleBase64DerCertResolvedViaConfiguredIntermediate_Succeeds() throws Exception {
        var bundle = hierarchy.issueDeviceG1("node-b", "SEC_NODE_V1");
        var verified = service.verifyDeviceCertificateChain(bundle.deviceCertBase64Der(), null);

        assertEquals("node-b", verified.serialNumber());
        assertEquals("SEC_NODE_V1", verified.modelCode());
        assertEquals(hierarchy.intermediateG1().serialHex(), verified.issuerCertSerial());
    }

    @Test
    void verifyExplicitIntermediateCertNotPreConfiguredOnServer_Succeeds() throws Exception {
        var bundle = hierarchy.issueDeviceG2("node-g2-01", "ENV_NODE_V1");
        var verified = service.verifyDeviceCertificateChain(
                bundle.deviceCertBase64Der(),
                bundle.intermediateCertBase64Der()
        );
        assertEquals("node-g2-01", verified.serialNumber());
        assertEquals(hierarchy.intermediateG2().serialHex(), verified.issuerCertSerial());
    }

    @Test
    void verifyRejectsRogueRootCa_ExpiredCert_DirectRootIssued_AndWrongPopKey() throws Exception {
        // 1. Rogue Root CA
        var rogueHierarchy = TestPkiFixtures.createHierarchy("Rogue Root CA");
        var rogueBundle = rogueHierarchy.issueDeviceG1("node-rogue", "ENV_NODE_V1");
        assertThrows(ForbiddenException.class,
                () -> service.verifyDeviceCertificateChain(rogueBundle.chainPem(), null));

        // 2. Expired device cert
        var expiredBundle = hierarchy.issueExpiredDeviceG1("node-expired", "ENV_NODE_V1");
        ForbiddenException expiredEx = assertThrows(ForbiddenException.class,
                () -> service.verifyDeviceCertificateChain(expiredBundle.chainPem(), null));
        assertEquals("pki.error.certificate_expired", expiredEx.getMessage());

        // 3. Leaf issued directly by Root CA (skipping Intermediate tier)
        var directRootBundle = hierarchy.issueDirectlyUnderRoot("node-direct", "ENV_NODE_V1");
        assertThrows(ForbiddenException.class,
                () -> service.verifyDeviceCertificateChain(
                        directRootBundle.deviceCertPem(),
                        hierarchy.root().pem()));

        // 4. Wrong private key signing the nonce
        var validBundle = hierarchy.issueDeviceG1("node-valid", "ENV_NODE_V1");
        var verified = service.verifyDeviceCertificateChain(validBundle.chainPem(), null);
        KeyPair attackerKp = TestPkiFixtures.generateP256();
        String nonce = "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789";
        String badSig = TestPkiFixtures.signNonce(attackerKp.getPrivate(), nonce, "SHA256withECDSA");
        assertThrows(ForbiddenException.class,
                () -> service.verifyProofOfPossession(verified.publicKey(), nonce, badSig));
    }
}
