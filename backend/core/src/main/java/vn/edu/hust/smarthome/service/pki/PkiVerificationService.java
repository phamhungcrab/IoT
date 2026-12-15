package vn.edu.hust.smarthome.service.pki;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bouncycastle.asn1.x500.RDN;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.style.BCStyle;
import org.bouncycastle.asn1.x500.style.IETFUtils;
import org.bouncycastle.cert.jcajce.JcaX509CertificateHolder;
import org.bouncycastle.jce.ECNamedCurveTable;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.jce.spec.ECNamedCurveParameterSpec;
import org.bouncycastle.util.io.pem.PemObject;
import org.bouncycastle.util.io.pem.PemReader;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.exception.ForbiddenException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Security;
import java.security.Signature;
import java.security.cert.CertPath;
import java.security.cert.CertPathValidator;
import java.security.cert.CertPathValidatorException;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateFactory;
import java.security.cert.CertificateNotYetValidException;
import java.security.cert.PKIXParameters;
import java.security.cert.TrustAnchor;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECFieldFp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

/**
 * Verifies 2-tier X.509 certificate chains (Offline Root CA -> Factory Intermediate CA -> Device Cert)
 * and ECDSA P-256 Proof-of-Possession signatures over challenge nonces.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PkiVerificationService {

    private static final String DEFAULT_ROOT_CA_CERT_PATH = "/app/certs/root-ca.cert.pem";

    private static final Pattern SERIAL_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{1,63}$");
    private static final Pattern MODEL_PATTERN = Pattern.compile("^[A-Z0-9][A-Z0-9_-]{1,63}$");
    private static final Pattern HEX_SIG_PATTERN = Pattern.compile("^[0-9a-fA-F]{128,152}$");

    static {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    private final SmarthomeProperties properties;
    private final ResourceLoader resourceLoader;

    private volatile X509Certificate rootCaCert;
    private final List<X509Certificate> knownIntermediates = new CopyOnWriteArrayList<>();

    public record VerifiedDeviceCert(
            String serialNumber,
            String modelCode,
            String certSerialNumber,
            String issuerCertSerial,
            String sha256Fingerprint,
            Instant notAfter,
            String subjectDn,
            PublicKey publicKey
    ) {
    }

    @PostConstruct
    public void initTrustStore() {
        try {
            SmarthomeProperties.Pki pki = properties.getPki();
            String configuredPath = pki.getRootCaCertPath();

            X509Certificate loadedRoot = null;
            String resolvedSource = null;

            if (configuredPath != null && !configuredPath.isBlank()) {
                resolvedSource = configuredPath.trim();
                loadedRoot = loadCertificateFromLocation(resolvedSource);
            } else if (Files.isRegularFile(Path.of(DEFAULT_ROOT_CA_CERT_PATH))) {
                resolvedSource = DEFAULT_ROOT_CA_CERT_PATH;
                loadedRoot = loadCertificateFromLocation(resolvedSource);
            }

            List<X509Certificate> loadedIntermediates = new ArrayList<>();
            if (pki.getTrustedIntermediateCertPaths() != null) {
                for (String path : pki.getTrustedIntermediateCertPaths()) {
                    if (path != null && !path.isBlank()) {
                        loadedIntermediates.add(loadCertificateFromLocation(path));
                    }
                }
            }

            if (loadedRoot != null) {
                if (loadedRoot.getBasicConstraints() < 0) {
                    throw new IllegalStateException("Configured Root CA certificate is not a CA: " + resolvedSource);
                }
                configureTrustStore(loadedRoot, loadedIntermediates);
                log.info("Loaded internal PKI Root CA trust anchor from {}: serial={}",
                        resolvedSource, toSerialHex(loadedRoot.getSerialNumber()));
            } else {
                log.warn("No internal PKI Root CA found (smarthome.pki.root-ca-cert-path is empty and {} does not exist)",
                        DEFAULT_ROOT_CA_CERT_PATH);
            }
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to initialize internal PKI trust store", ex);
        }
    }

    public void configureTrustStore(X509Certificate rootCa, List<X509Certificate> intermediates) {
        this.rootCaCert = rootCa;
        this.knownIntermediates.clear();
        if (intermediates != null) {
            this.knownIntermediates.addAll(intermediates);
        }
    }

    public VerifiedDeviceCert verifyDeviceCertificateChain(String deviceCertInput, String optionalIntermediateCertInput) {
        X509Certificate anchor = this.rootCaCert;
        if (anchor == null) {
            throw new ForbiddenException("pki.error.trust_anchor_not_configured");
        }

        List<X509Certificate> deviceCerts = parseCertificates(deviceCertInput);
        if (deviceCerts.isEmpty() || deviceCerts.size() > 2) {
            throw new ForbiddenException("pki.error.invalid_certificate_format");
        }

        X509Certificate leafCert = deviceCerts.get(0);
        X509Certificate intermediateCert = resolveIntermediateCert(leafCert, deviceCerts, optionalIntermediateCertInput);
        if (intermediateCert == null) {
            throw new ForbiddenException("pki.error.intermediate_cert_missing");
        }

        // Enforce strict 2-tier separation: leaf must NOT be a CA and must NOT be issued directly by Root CA
        if (leafCert.getBasicConstraints() != -1) {
            throw new ForbiddenException("pki.error.invalid_certificate_chain");
        }
        if (intermediateCert.getBasicConstraints() < 0
                || intermediateCert.getSubjectX500Principal().equals(anchor.getSubjectX500Principal())) {
            throw new ForbiddenException("pki.error.invalid_certificate_chain");
        }

        boolean[] keyUsage = leafCert.getKeyUsage();
        if (keyUsage != null && (keyUsage.length == 0 || !keyUsage[0])) {
            throw new ForbiddenException("pki.error.invalid_certificate_chain");
        }

        validateEcP256PublicKey(leafCert.getPublicKey());

        try {
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            CertPath certPath = cf.generateCertPath(List.of(leafCert, intermediateCert));
            PKIXParameters pkixParams = new PKIXParameters(Set.of(new TrustAnchor(anchor, null)));
            pkixParams.setRevocationEnabled(false);
            pkixParams.setDate(new Date());

            CertPathValidator validator = CertPathValidator.getInstance("PKIX", BouncyCastleProvider.PROVIDER_NAME);
            validator.validate(certPath, pkixParams);
        } catch (CertPathValidatorException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof CertificateExpiredException || cause instanceof CertificateNotYetValidException) {
                throw new ForbiddenException("pki.error.certificate_expired");
            }
            throw new ForbiddenException("pki.error.invalid_certificate_chain");
        } catch (GeneralSecurityException ex) {
            throw new ForbiddenException("pki.error.invalid_certificate_chain");
        }

        try {
            X500Name subject = new JcaX509CertificateHolder(leafCert).getSubject();
            String serialNumber = extractSingleRdn(subject, BCStyle.CN, SERIAL_PATTERN);
            String modelCode = extractSingleRdn(subject, BCStyle.OU, MODEL_PATTERN);

            String certSerialHex = toSerialHex(leafCert.getSerialNumber());
            String issuerSerialHex = toSerialHex(intermediateCert.getSerialNumber());
            String fingerprint = sha256Hex(leafCert.getEncoded());
            Instant notAfter = leafCert.getNotAfter().toInstant();

            return new VerifiedDeviceCert(
                    serialNumber,
                    modelCode,
                    certSerialHex,
                    issuerSerialHex,
                    fingerprint,
                    notAfter,
                    subject.toString(),
                    leafCert.getPublicKey()
            );
        } catch (ForbiddenException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ForbiddenException("pki.error.invalid_certificate_subject");
        }
    }

    public void verifyProofOfPossession(PublicKey devicePublicKey, String nonce, String signatureEncoded) {
        if (devicePublicKey == null || nonce == null || nonce.isBlank()
                || signatureEncoded == null || signatureEncoded.isBlank()) {
            throw new ForbiddenException("pki.error.invalid_pop_signature");
        }

        byte[] sigBytes = decodeSignatureBytes(signatureEncoded.trim());
        byte[] message = nonce.getBytes(StandardCharsets.UTF_8);

        try {
            String alg = (sigBytes.length == 64 && sigBytes[0] != 0x30)
                    ? "SHA256withPLAIN-ECDSA"
                    : "SHA256withECDSA";
            Signature verifier = Signature.getInstance(alg, BouncyCastleProvider.PROVIDER_NAME);
            verifier.initVerify(devicePublicKey);
            verifier.update(message);
            if (!verifier.verify(sigBytes)) {
                throw new ForbiddenException("pki.error.invalid_pop_signature");
            }
        } catch (ForbiddenException ex) {
            throw ex;
        } catch (GeneralSecurityException ex) {
            throw new ForbiddenException("pki.error.invalid_pop_signature");
        }
    }

    private X509Certificate resolveIntermediateCert(
            X509Certificate leafCert,
            List<X509Certificate> deviceCerts,
            String optionalIntermediateCertInput
    ) {
        if (optionalIntermediateCertInput != null && !optionalIntermediateCertInput.isBlank()) {
            List<X509Certificate> interCerts = parseCertificates(optionalIntermediateCertInput);
            if (interCerts.size() != 1) {
                throw new ForbiddenException("pki.error.invalid_certificate_format");
            }
            return interCerts.get(0);
        }
        if (deviceCerts.size() == 2) {
            return deviceCerts.get(1);
        }
        for (X509Certificate candidate : knownIntermediates) {
            if (candidate.getSubjectX500Principal().equals(leafCert.getIssuerX500Principal())) {
                return candidate;
            }
        }
        return null;
    }

    private List<X509Certificate> parseCertificates(String input) {
        if (input == null || input.isBlank()) {
            throw new ForbiddenException("pki.error.invalid_certificate_format");
        }
        String trimmed = input.trim();
        try {
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            if (trimmed.contains("-----BEGIN CERTIFICATE-----")) {
                List<X509Certificate> result = new ArrayList<>();
                try (PemReader reader = new PemReader(new StringReader(trimmed))) {
                    PemObject obj;
                    while ((obj = reader.readPemObject()) != null) {
                        if (!"CERTIFICATE".equalsIgnoreCase(obj.getType())) {
                            throw new ForbiddenException("pki.error.invalid_certificate_format");
                        }
                        result.add((X509Certificate) cf.generateCertificate(new ByteArrayInputStream(obj.getContent())));
                    }
                }
                if (result.isEmpty()) {
                    throw new ForbiddenException("pki.error.invalid_certificate_format");
                }
                return result;
            }

            String sanitizedBase64 = trimmed.replaceAll("\\s+", "");
            byte[] derBytes = Base64.getDecoder().decode(sanitizedBase64);
            X509Certificate cert = (X509Certificate) cf.generateCertificate(new ByteArrayInputStream(derBytes));
            return List.of(cert);
        } catch (ForbiddenException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ForbiddenException("pki.error.invalid_certificate_format");
        }
    }

    private X509Certificate loadCertificateFromLocation(String location) throws GeneralSecurityException, IOException {
        String trimmed = location.trim();
        byte[] content;
        if (trimmed.startsWith("classpath:") || trimmed.startsWith("file:")) {
            Resource resource = resourceLoader.getResource(trimmed);
            try (var is = resource.getInputStream()) {
                content = is.readAllBytes();
            }
        } else {
            content = Files.readAllBytes(Path.of(trimmed));
        }
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        return (X509Certificate) cf.generateCertificate(new ByteArrayInputStream(content));
    }

    private void validateEcP256PublicKey(PublicKey publicKey) {
        if (!(publicKey instanceof ECPublicKey ecKey)) {
            throw new ForbiddenException("pki.error.unsupported_key_algorithm");
        }
        var params = ecKey.getParams();
        if (params == null || !(params.getCurve().getField() instanceof ECFieldFp field)
                || field.getFieldSize() != 256) {
            throw new ForbiddenException("pki.error.unsupported_key_algorithm");
        }
        ECNamedCurveParameterSpec p256 = ECNamedCurveTable.getParameterSpec("secp256r1");
        if (!p256.getN().equals(params.getOrder())) {
            throw new ForbiddenException("pki.error.unsupported_key_algorithm");
        }
    }

    private String extractSingleRdn(X500Name name, org.bouncycastle.asn1.ASN1ObjectIdentifier oid, Pattern pattern) {
        RDN[] rdns = name.getRDNs(oid);
        if (rdns == null || rdns.length != 1 || rdns[0].isMultiValued() || rdns[0].getFirst() == null) {
            throw new ForbiddenException("pki.error.invalid_certificate_subject");
        }
        String value = IETFUtils.valueToString(rdns[0].getFirst().getValue()).trim();
        if (!pattern.matcher(value).matches()) {
            throw new ForbiddenException("pki.error.invalid_certificate_subject");
        }
        return value;
    }

    private byte[] decodeSignatureBytes(String signatureEncoded) {
        try {
            if (HEX_SIG_PATTERN.matcher(signatureEncoded).matches() && (signatureEncoded.length() % 2 == 0)) {
                return HexFormat.of().parseHex(signatureEncoded);
            }
            return Base64.getDecoder().decode(signatureEncoded);
        } catch (IllegalArgumentException ex) {
            try {
                return Base64.getUrlDecoder().decode(signatureEncoded);
            } catch (IllegalArgumentException ex2) {
                throw new ForbiddenException("pki.error.invalid_pop_signature");
            }
        }
    }

    private static String toSerialHex(BigInteger serial) {
        return serial.toString(16).toUpperCase(Locale.ROOT);
    }

    private static String sha256Hex(byte[] encoded) throws GeneralSecurityException {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(encoded);
        return HexFormat.of().withUpperCase().formatHex(digest);
    }
}