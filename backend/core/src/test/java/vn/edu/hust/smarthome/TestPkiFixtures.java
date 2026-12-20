package vn.edu.hust.smarthome;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import vn.edu.hust.smarthome.service.ThingsboardGateway;
import vn.edu.hust.smarthome.service.pki.PkiVerificationService;

import java.io.StringWriter;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Security;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

public final class TestPkiFixtures {

    static {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Hierarchy SHARED = createHierarchy("Smarthome Test Root CA");

    private TestPkiFixtures() {
    }

    public static Hierarchy sharedHierarchy() {
        return SHARED;
    }

    public static Hierarchy createHierarchy(String rootCn) {
        try {
            KeyPair rootKp = generateP256();
            X500Name rootSubject = new X500Name("C=VN, O=HUST Smarthome Test, CN=" + rootCn);
            X509Certificate rootCert = buildCert(
                    rootSubject, rootSubject, rootKp.getPublic(), rootKp.getPrivate(),
                    Instant.now().minusSeconds(300), Instant.now().plus(3650, ChronoUnit.DAYS),
                    new BasicConstraints(1), KeyUsage.keyCertSign | KeyUsage.cRLSign, false, null
            );

            KeyPair inter1Kp = generateP256();
            X500Name inter1Subject = new X500Name("C=VN, O=HUST Smarthome Test, OU=factory-g1, CN=Test Issuing CA G1");
            X509Certificate inter1Cert = buildCert(
                    rootSubject, inter1Subject, inter1Kp.getPublic(), rootKp.getPrivate(),
                    Instant.now().minusSeconds(300), Instant.now().plus(1825, ChronoUnit.DAYS),
                    new BasicConstraints(0), KeyUsage.keyCertSign | KeyUsage.cRLSign, false, rootCert
            );

            KeyPair inter2Kp = generateP256();
            X500Name inter2Subject = new X500Name("C=VN, O=HUST Smarthome Test, OU=factory-g2, CN=Test Issuing CA G2");
            X509Certificate inter2Cert = buildCert(
                    rootSubject, inter2Subject, inter2Kp.getPublic(), rootKp.getPrivate(),
                    Instant.now().minusSeconds(300), Instant.now().plus(1825, ChronoUnit.DAYS),
                    new BasicConstraints(0), KeyUsage.keyCertSign | KeyUsage.cRLSign, false, rootCert
            );

            return new Hierarchy(
                    new CaNode(rootCert, rootKp.getPrivate()),
                    new CaNode(inter1Cert, inter1Kp.getPrivate()),
                    new CaNode(inter2Cert, inter2Kp.getPrivate())
            );
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to build test PKI hierarchy", ex);
        }
    }

    public record CaNode(X509Certificate certificate, PrivateKey privateKey) {
        public String serialHex() {
            return certificate.getSerialNumber().toString(16).toUpperCase(Locale.ROOT);
        }

        public String pem() {
            return TestPkiFixtures.toPem(certificate);
        }
    }

    public record DeviceBundle(
            String serialNumber,
            String modelCode,
            X509Certificate certificate,
            X509Certificate intermediateCertificate,
            PrivateKey privateKey
    ) {
        public String certSerialHex() {
            return certificate.getSerialNumber().toString(16).toUpperCase(Locale.ROOT);
        }

        public String deviceCertPem() {
            return TestPkiFixtures.toPem(certificate);
        }

        public String chainPem() {
            return TestPkiFixtures.toPem(certificate) + TestPkiFixtures.toPem(intermediateCertificate);
        }

        public String deviceCertBase64Der() throws Exception {
            return Base64.getEncoder().encodeToString(certificate.getEncoded());
        }

        public String intermediateCertBase64Der() throws Exception {
            return Base64.getEncoder().encodeToString(intermediateCertificate.getEncoded());
        }

        public String signNonceDerBase64(String nonce) throws Exception {
            return TestPkiFixtures.signNonce(privateKey, nonce, "SHA256withECDSA");
        }

        public String signNoncePlain64Base64(String nonce) throws Exception {
            return TestPkiFixtures.signNonce(privateKey, nonce, "SHA256withPLAIN-ECDSA");
        }
    }

    public static final class Hierarchy {
        private final CaNode root;
        private final CaNode intermediateG1;
        private final CaNode intermediateG2;

        public Hierarchy(CaNode root, CaNode intermediateG1, CaNode intermediateG2) {
            this.root = root;
            this.intermediateG1 = intermediateG1;
            this.intermediateG2 = intermediateG2;
        }

        public CaNode root() {
            return root;
        }

        public CaNode intermediateG1() {
            return intermediateG1;
        }

        public CaNode intermediateG2() {
            return intermediateG2;
        }

        public DeviceBundle issueDeviceG1(String serialNumber, String modelCode) {
            return issueDevice(intermediateG1, serialNumber, modelCode,
                    Instant.now().minusSeconds(300), Instant.now().plus(365, ChronoUnit.DAYS));
        }

        public DeviceBundle issueDeviceG2(String serialNumber, String modelCode) {
            return issueDevice(intermediateG2, serialNumber, modelCode,
                    Instant.now().minusSeconds(300), Instant.now().plus(365, ChronoUnit.DAYS));
        }

        public DeviceBundle issueExpiredDeviceG1(String serialNumber, String modelCode) {
            return issueDevice(intermediateG1, serialNumber, modelCode,
                    Instant.now().minus(30, ChronoUnit.DAYS), Instant.now().minus(1, ChronoUnit.DAYS));
        }

        public DeviceBundle issueDirectlyUnderRoot(String serialNumber, String modelCode) {
            return issueDevice(root, serialNumber, modelCode,
                    Instant.now().minusSeconds(300), Instant.now().plus(365, ChronoUnit.DAYS));
        }

        public DeviceBundle issueDevice(
                CaNode issuer,
                String serialNumber,
                String modelCode,
                Instant notBefore,
                Instant notAfter
        ) {
            try {
                KeyPair kp = generateP256();
                X500Name issuerDn = new X509CertificateHolder(issuer.certificate().getEncoded()).getSubject();
                X500Name subjectDn = new X500Name(
                        "C=VN, O=HUST Smarthome Test, OU=" + modelCode + ", CN=" + serialNumber
                );
                X509Certificate cert = buildCert(
                        issuerDn, subjectDn, kp.getPublic(), issuer.privateKey(),
                        notBefore, notAfter,
                        new BasicConstraints(false), KeyUsage.digitalSignature, true, issuer.certificate()
                );
                return new DeviceBundle(serialNumber, modelCode, cert, issuer.certificate(), kp.getPrivate());
            } catch (Exception ex) {
                throw new IllegalStateException("Failed to issue test device cert", ex);
            }
        }
    }

    public static String signNonce(PrivateKey privateKey, String nonce, String algorithm) throws Exception {
        Signature sig = Signature.getInstance(algorithm, BouncyCastleProvider.PROVIDER_NAME);
        sig.initSign(privateKey, RANDOM);
        sig.update(nonce.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(sig.sign());
    }

    public static KeyPair generateP256() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC", BouncyCastleProvider.PROVIDER_NAME);
        kpg.initialize(new ECGenParameterSpec("secp256r1"), RANDOM);
        return kpg.generateKeyPair();
    }

    public static String toPem(X509Certificate cert) {
        try {
            StringWriter sw = new StringWriter();
            try (JcaPEMWriter writer = new JcaPEMWriter(sw)) {
                writer.writeObject(cert);
            }
            return sw.toString();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static X509Certificate buildCert(
            X500Name issuer,
            X500Name subject,
            PublicKey subjectKey,
            PrivateKey signingKey,
            Instant notBefore,
            Instant notAfter,
            BasicConstraints basicConstraints,
            int keyUsageBits,
            boolean clientAuthEku,
            X509Certificate issuerCert
    ) throws Exception {
        BigInteger serial;
        do {
            serial = new BigInteger(128, RANDOM);
        } while (serial.signum() <= 0);

        JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                issuer, serial, Date.from(notBefore), Date.from(notAfter), subject, subjectKey
        );
        JcaX509ExtensionUtils extUtils = new JcaX509ExtensionUtils();
        builder.addExtension(Extension.basicConstraints, true, basicConstraints);
        builder.addExtension(Extension.keyUsage, true, new KeyUsage(keyUsageBits));
        if (clientAuthEku) {
            builder.addExtension(Extension.extendedKeyUsage, false, new ExtendedKeyUsage(KeyPurposeId.id_kp_clientAuth));
        }
        builder.addExtension(Extension.subjectKeyIdentifier, false, extUtils.createSubjectKeyIdentifier(subjectKey));
        if (issuerCert != null) {
            builder.addExtension(Extension.authorityKeyIdentifier, false, extUtils.createAuthorityKeyIdentifier(issuerCert));
        }

        ContentSigner signer = new JcaContentSignerBuilder("SHA256withECDSA")
                .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                .build(signingKey);
        return new JcaX509CertificateConverter()
                .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                .getCertificate(builder.build(signer));
    }

    @TestConfiguration
    public static class TestIntegrationConfig {

        @Bean
        @Primary
        public RecordingThingsboardGateway recordingThingsboardGateway(PkiVerificationService pkiVerificationService) {
            Hierarchy h = sharedHierarchy();
            pkiVerificationService.configureTrustStore(h.root().certificate(), List.of(h.intermediateG1().certificate()));
            return new RecordingThingsboardGateway();
        }
    }

    public static class RecordingThingsboardGateway implements ThingsboardGateway {

        private final AtomicInteger counter = new AtomicInteger(1);
        public final Map<String, TbProvisionCommand> provisionedCommands = new ConcurrentHashMap<>();
        public final Map<String, String> activeTokens = new ConcurrentHashMap<>();
        public final List<String> deletedTbDeviceIds = new CopyOnWriteArrayList<>();
        public final List<TbOtaUploadCommand> uploadedOtaPackages = new CopyOnWriteArrayList<>();

        @Override
        public TbProvisionResult provisionDevice(TbProvisionCommand command) {
            String tbId = UUID.randomUUID().toString();
            String token = "tb_tok_" + counter.getAndIncrement() + "_" + UUID.randomUUID().toString().substring(0, 8);
            provisionedCommands.put(tbId, command);
            activeTokens.put(tbId, token);
            return new TbProvisionResult(tbId, command.serialNumber(), token);
        }

        @Override
        public String rotateAccessToken(String tbDeviceId) {
            String token = "tb_rot_" + counter.getAndIncrement() + "_" + UUID.randomUUID().toString().substring(0, 8);
            activeTokens.put(tbDeviceId, token);
            return token;
        }

        @Override
        public void deleteDeviceSafely(String tbDeviceId) {
            if (tbDeviceId != null) {
                deletedTbDeviceIds.add(tbDeviceId);
                activeTokens.remove(tbDeviceId);
            }
        }

        @Override
        public Map<String, List<TbTimeseriesPoint>> getTimeseriesHistory(
                String tbDeviceId,
                List<String> keys,
                Instant startTs,
                Instant endTs,
                Long intervalMs,
                String agg,
                Integer limit
        ) {
            return Map.of();
        }

        @Override
        public Map<String, TbTimeseriesPoint> getLatestTimeseries(String tbDeviceId, List<String> keys) {
            return Map.of();
        }

        @Override
        public Map<String, Object> getAttributesByScope(String tbDeviceId, String scope, List<String> keys) {
            return Map.of();
        }

        @Override
        public TbOtaUploadResult uploadOtaPackage(TbOtaUploadCommand command) {
            uploadedOtaPackages.add(command);
            String otaId = UUID.randomUUID().toString();
            String profileId = UUID.randomUUID().toString();
            return new TbOtaUploadResult(
                    otaId,
                    profileId,
                    command.title(),
                    command.version(),
                    command.title() + " " + command.version(),
                    command.fileName(),
                    command.firmwareBytes().length,
                    "SHA256",
                    command.checksumSha256(),
                    Instant.now()
            );
        }

        public void reset() {
            provisionedCommands.clear();
            activeTokens.clear();
            deletedTbDeviceIds.clear();
            uploadedOtaPackages.clear();
        }
    }
}
