package vn.edu.hust.smarthome.pki;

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
import org.bouncycastle.openssl.PEMKeyPair;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.openssl.jcajce.JcaPKCS8Generator;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.pkcs.PKCS8EncryptedPrivateKeyInfo;

import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Security;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Generates and manages a 2-tier ECDSA P-256 PKI hierarchy:
 * Offline Root CA (pathLen=1) -> Factory Intermediate CA (pathLen=0) -> Device Certificate (CA=false).
 */
public final class PkiCertificateGenerator {

    private static final String EC_CURVE = "secp256r1";
    private static final String SIG_ALG = "SHA256withECDSA";
    private static final Pattern SERIAL_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{1,63}$");
    private static final Pattern MODEL_PATTERN = Pattern.compile("^[A-Z0-9][A-Z0-9_-]{1,63}$");

    private final SecureRandom secureRandom = new SecureRandom();

    static {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    public record GeneratedMaterial(
            X509Certificate certificate,
            PrivateKey privateKey,
            String serialHex,
            String sha256Fingerprint
    ) {
    }

    public GeneratedMaterial initRootCa(Path outDir, String commonName, int validityDays)
            throws GeneralSecurityException, IOException {
        if (commonName == null || commonName.isBlank()) {
            commonName = "Smarthome Internal Root CA";
        }
        Files.createDirectories(outDir);

        KeyPair keyPair = generateEcP256KeyPair();
        X500Name subject = new X500Name("C=VN, O=HUST Smarthome IoT, CN=" + escapeDnValue(commonName.trim()));
        BigInteger serial = nextPositiveSerial();
        Instant now = Instant.now();
        Date notBefore = Date.from(now.minusSeconds(300));
        Date notAfter = Date.from(now.plus(validityDays, ChronoUnit.DAYS));

        JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                subject, serial, notBefore, notAfter, subject, keyPair.getPublic()
        );
        JcaX509ExtensionUtils extUtils = new JcaX509ExtensionUtils();
        builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(1));
        builder.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.keyCertSign | KeyUsage.cRLSign));
        builder.addExtension(Extension.subjectKeyIdentifier, false, extUtils.createSubjectKeyIdentifier(keyPair.getPublic()));

        X509Certificate cert = signCertificate(builder, keyPair.getPrivate());
        writePrivateKeyPem(outDir.resolve("root-ca.key.pem"), keyPair.getPrivate());
        writeCertificatePem(outDir.resolve("root-ca.cert.pem"), cert);
        Files.write(outDir.resolve("root-ca.cert.der"), cert.getEncoded());

        return new GeneratedMaterial(cert, keyPair.getPrivate(), toSerialHex(serial), sha256Hex(cert.getEncoded()));
    }

    public GeneratedMaterial issueIntermediateCa(Path rootDir, Path outDir, String stationName, int validityDays)
            throws GeneralSecurityException, IOException {
        if (stationName == null || !SERIAL_PATTERN.matcher(stationName.trim()).matches()) {
            throw new IllegalArgumentException("Invalid station name: " + stationName);
        }
        String cleanStation = stationName.trim();
        Files.createDirectories(outDir);

        PrivateKey rootKey = loadPrivateKeyPem(rootDir.resolve("root-ca.key.pem"));
        X509Certificate rootCert = loadCertificate(rootDir.resolve("root-ca.cert.pem"));

        KeyPair interKeyPair = generateEcP256KeyPair();
        X500Name issuer = new X509CertificateHolder(rootCert.getEncoded()).getSubject();
        X500Name subject = new X500Name(
                "C=VN, O=HUST Smarthome IoT, OU=" + escapeDnValue(cleanStation)
                        + ", CN=Smarthome Factory Issuing CA - " + escapeDnValue(cleanStation)
        );
        BigInteger serial = nextPositiveSerial();
        Instant now = Instant.now();
        Date notBefore = Date.from(now.minusSeconds(300));
        Date notAfter = Date.from(now.plus(validityDays, ChronoUnit.DAYS));

        JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                issuer, serial, notBefore, notAfter, subject, interKeyPair.getPublic()
        );
        JcaX509ExtensionUtils extUtils = new JcaX509ExtensionUtils();
        builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(0));
        builder.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.keyCertSign | KeyUsage.cRLSign));
        builder.addExtension(Extension.subjectKeyIdentifier, false, extUtils.createSubjectKeyIdentifier(interKeyPair.getPublic()));
        builder.addExtension(Extension.authorityKeyIdentifier, false, extUtils.createAuthorityKeyIdentifier(rootCert));

        X509Certificate interCert = signCertificate(builder, rootKey);
        writePrivateKeyPem(outDir.resolve("intermediate.key.pem"), interKeyPair.getPrivate());
        writeCertificatePem(outDir.resolve("intermediate.cert.pem"), interCert);
        Files.write(outDir.resolve("intermediate.cert.der"), interCert.getEncoded());

        return new GeneratedMaterial(interCert, interKeyPair.getPrivate(), toSerialHex(serial), sha256Hex(interCert.getEncoded()));
    }

    public GeneratedMaterial issueDeviceCert(
            Path intermediateDir,
            Path outDir,
            String serialNumber,
            String modelCode,
            int validityDays
    ) throws GeneralSecurityException, IOException {
        if (serialNumber == null || !SERIAL_PATTERN.matcher(serialNumber.trim()).matches()) {
            throw new IllegalArgumentException("Invalid device serial_number (expected ^[A-Za-z0-9][A-Za-z0-9._-]{1,63}$): " + serialNumber);
        }
        if (modelCode == null || !MODEL_PATTERN.matcher(modelCode.trim()).matches()) {
            throw new IllegalArgumentException("Invalid model_code (expected ^[A-Z0-9][A-Z0-9_-]{1,63}$): " + modelCode);
        }

        String cleanSerial = serialNumber.trim();
        String cleanModel = modelCode.trim();
        Files.createDirectories(outDir);

        PrivateKey interKey = loadPrivateKeyPem(intermediateDir.resolve("intermediate.key.pem"));
        X509Certificate interCert = loadCertificate(intermediateDir.resolve("intermediate.cert.pem"));

        KeyPair deviceKeyPair = generateEcP256KeyPair();
        X500Name issuer = new X509CertificateHolder(interCert.getEncoded()).getSubject();
        X500Name subject = new X500Name(
                "C=VN, O=HUST Smarthome IoT, OU=" + escapeDnValue(cleanModel)
                        + ", CN=" + escapeDnValue(cleanSerial)
        );
        BigInteger serial = nextPositiveSerial();
        Instant now = Instant.now();
        Date notBefore = Date.from(now.minusSeconds(300));
        Date notAfter = Date.from(now.plus(validityDays, ChronoUnit.DAYS));

        JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                issuer, serial, notBefore, notAfter, subject, deviceKeyPair.getPublic()
        );
        JcaX509ExtensionUtils extUtils = new JcaX509ExtensionUtils();
        builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(false));
        builder.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.digitalSignature));
        builder.addExtension(Extension.extendedKeyUsage, false, new ExtendedKeyUsage(KeyPurposeId.id_kp_clientAuth));
        builder.addExtension(Extension.subjectKeyIdentifier, false, extUtils.createSubjectKeyIdentifier(deviceKeyPair.getPublic()));
        builder.addExtension(Extension.authorityKeyIdentifier, false, extUtils.createAuthorityKeyIdentifier(interCert));

        X509Certificate deviceCert = signCertificate(builder, interKey);
        byte[] deviceKeyPkcs8 = deviceKeyPair.getPrivate().getEncoded();
        byte[] deviceCertDer = deviceCert.getEncoded();
        byte[] interCertDer = interCert.getEncoded();
        String serialHex = toSerialHex(serial);

        writePrivateKeyPem(outDir.resolve("device.key.pem"), deviceKeyPair.getPrivate());
        Files.write(outDir.resolve("device.key.der"), deviceKeyPkcs8);
        writeCertificatePem(outDir.resolve("device.cert.pem"), deviceCert);
        Files.write(outDir.resolve("device.cert.der"), deviceCertDer);
        writeCertificatePem(outDir.resolve("intermediate.cert.pem"), interCert);
        Files.write(outDir.resolve("intermediate.cert.der"), interCertDer);

        String chainPem = toPemString(deviceCert) + toPemString(interCert);
        Files.writeString(outDir.resolve("device-chain.cert.pem"), chainPem, StandardCharsets.UTF_8);

        String qrJson = String.format(
                Locale.ROOT,
                "{\"v\":1,\"sn\":\"%s\",\"mc\":\"%s\",\"cert_sn\":\"%s\"}%n",
                cleanSerial, cleanModel, serialHex
        );
        Files.writeString(outDir.resolve("qr_payload.json"), qrJson, StandardCharsets.UTF_8);

        String headerContent = buildCppProvisionHeader(cleanSerial, cleanModel, serialHex, deviceCertDer, interCertDer, deviceKeyPkcs8);
        Files.writeString(outDir.resolve("device_pki_provision.h"), headerContent, StandardCharsets.UTF_8);

        return new GeneratedMaterial(deviceCert, deviceKeyPair.getPrivate(), serialHex, sha256Hex(deviceCertDer));
    }

    public String signNonce(Path privateKeyPem, String nonce) throws GeneralSecurityException, IOException {
        if (nonce == null || nonce.isBlank()) {
            throw new IllegalArgumentException("Nonce must not be blank");
        }
        PrivateKey privateKey = loadPrivateKeyPem(privateKeyPem);
        Signature signature = Signature.getInstance(SIG_ALG, BouncyCastleProvider.PROVIDER_NAME);
        signature.initSign(privateKey, secureRandom);
        signature.update(nonce.getBytes(StandardCharsets.UTF_8));
        byte[] signed = signature.sign();
        return Base64.getEncoder().encodeToString(signed);
    }

    public static X509Certificate loadCertificate(Path certPath) throws GeneralSecurityException, IOException {
        byte[] bytes = Files.readAllBytes(certPath);
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        try (var is = new java.io.ByteArrayInputStream(bytes)) {
            return (X509Certificate) cf.generateCertificate(is);
        }
    }

    public static PrivateKey loadPrivateKeyPem(Path keyPath) throws GeneralSecurityException, IOException {
        try (Reader reader = Files.newBufferedReader(keyPath, StandardCharsets.UTF_8);
             PEMParser pemParser = new PEMParser(reader)) {
            Object obj = pemParser.readObject();
            JcaPEMKeyConverter converter = new JcaPEMKeyConverter().setProvider(BouncyCastleProvider.PROVIDER_NAME);
            if (obj instanceof PEMKeyPair pair) {
                return converter.getKeyPair(pair).getPrivate();
            }
            if (obj instanceof org.bouncycastle.asn1.pkcs.PrivateKeyInfo pkInfo) {
                return converter.getPrivateKey(pkInfo);
            }
            if (obj instanceof PKCS8EncodedKeySpec spec) {
                return KeyFactory.getInstance("EC").generatePrivate(spec);
            }
            if (obj instanceof PKCS8EncryptedPrivateKeyInfo) {
                throw new IllegalArgumentException("Encrypted private keys are not supported by CLI helper");
            }
            throw new IllegalArgumentException("Unsupported private key object in " + keyPath + ": " + obj);
        }
    }

    private KeyPair generateEcP256KeyPair() throws GeneralSecurityException {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC", BouncyCastleProvider.PROVIDER_NAME);
        kpg.initialize(new ECGenParameterSpec(EC_CURVE), secureRandom);
        return kpg.generateKeyPair();
    }

    private BigInteger nextPositiveSerial() {
        BigInteger serial;
        do {
            serial = new BigInteger(128, secureRandom);
        } while (serial.signum() <= 0);
        return serial;
    }

    private X509Certificate signCertificate(JcaX509v3CertificateBuilder builder, PrivateKey signingKey)
            throws GeneralSecurityException {
        try {
            ContentSigner signer = new JcaContentSignerBuilder(SIG_ALG)
                    .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                    .build(signingKey);
            X509CertificateHolder holder = builder.build(signer);
            return new JcaX509CertificateConverter()
                    .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                    .getCertificate(holder);
        } catch (Exception ex) {
            if (ex instanceof GeneralSecurityException gse) {
                throw gse;
            }
            throw new GeneralSecurityException("Failed to sign X.509 certificate", ex);
        }
    }

    private void writePrivateKeyPem(Path path, PrivateKey privateKey) throws IOException {
        try (JcaPEMWriter writer = new JcaPEMWriter(Files.newBufferedWriter(path, StandardCharsets.UTF_8))) {
            writer.writeObject(new JcaPKCS8Generator(privateKey, null));
        }
    }

    private void writeCertificatePem(Path path, X509Certificate cert) throws IOException {
        Files.writeString(path, toPemString(cert), StandardCharsets.UTF_8);
    }

    private String toPemString(X509Certificate cert) throws IOException {
        StringWriter sw = new StringWriter();
        try (JcaPEMWriter writer = new JcaPEMWriter(sw)) {
            writer.writeObject(cert);
        }
        return sw.toString();
    }

    private String toSerialHex(BigInteger serial) {
        return serial.toString(16).toUpperCase(Locale.ROOT);
    }

    private String sha256Hex(byte[] data) throws GeneralSecurityException {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
        return HexFormat.of().withUpperCase().formatHex(digest);
    }

    private String escapeDnValue(String value) {
        return value.replace("\\", "\\\\")
                .replace(",", "\\,")
                .replace("+", "\\+")
                .replace("\"", "\\\"")
                .replace("<", "\\<")
                .replace(">", "\\>")
                .replace(";", "\\;");
    }

    private String buildCppProvisionHeader(
            String serialNumber,
            String modelCode,
            String certSerialHex,
            byte[] deviceCertDer,
            byte[] interCertDer,
            byte[] deviceKeyPkcs8
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("#pragma once\n\n");
        sb.append("#include <cstddef>\n");
        sb.append("#include <cstdint>\n\n");
        sb.append("// Factory provisioned X.509 material (DO NOT COMMIT TO GIT)\n");
        sb.append("namespace device_pki {\n\n");
        sb.append("constexpr const char* kDeviceSerialNumber = \"").append(serialNumber).append("\";\n");
        sb.append("constexpr const char* kDeviceModelCode = \"").append(modelCode).append("\";\n");
        sb.append("constexpr const char* kDeviceCertSerialHex = \"").append(certSerialHex).append("\";\n\n");
        appendByteArray(sb, "kDeviceCertDer", deviceCertDer);
        appendByteArray(sb, "kIntermediateCaCertDer", interCertDer);
        appendByteArray(sb, "kDevicePrivateKeyPkcs8Der", deviceKeyPkcs8);
        sb.append("}  // namespace device_pki\n");
        return sb.toString();
    }

    private void appendByteArray(StringBuilder sb, String name, byte[] bytes) {
        sb.append("constexpr uint8_t ").append(name).append("[] = {\n");
        for (int i = 0; i < bytes.length; i++) {
            if (i % 12 == 0) {
                sb.append("    ");
            }
            sb.append(String.format(Locale.ROOT, "0x%02X", bytes[i] & 0xFF));
            if (i + 1 < bytes.length) {
                sb.append(',');
                if ((i + 1) % 12 != 0) {
                    sb.append(' ');
                }
            }
            if ((i + 1) % 12 == 0 || i + 1 == bytes.length) {
                sb.append('\n');
            }
        }
        sb.append("};\n");
        sb.append("constexpr std::size_t ").append(name).append("Len = ").append(bytes.length).append(";\n\n");
    }
}
