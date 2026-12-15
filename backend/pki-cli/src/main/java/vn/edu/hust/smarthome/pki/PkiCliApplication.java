package vn.edu.hust.smarthome.pki;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Command-line entry point for the 2-tier internal PKI factory workflow.
 */
public final class PkiCliApplication {

    private PkiCliApplication() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0 || "--help".equals(args[0]) || "-h".equals(args[0])) {
            printUsage();
            return;
        }

        String command = args[0];
        Map<String, String> opts = parseOptions(args, 1);
        PkiCertificateGenerator generator = new PkiCertificateGenerator();

        switch (command) {
            case "init-root-ca" -> {
                Path outDir = Path.of(requireOpt(opts, "out-dir"));
                String cn = opts.getOrDefault("cn", "Smarthome Internal Root CA");
                int days = Integer.parseInt(opts.getOrDefault("days", "5475"));
                var mat = generator.initRootCa(outDir, cn, days);
                System.out.println("Initialized Offline Root CA");
                System.out.println("  out_dir:     " + outDir.toAbsolutePath());
                System.out.println("  cert_serial: " + mat.serialHex());
                System.out.println("  sha256:      " + mat.sha256Fingerprint());
            }
            case "issue-intermediate-ca" -> {
                Path rootDir = Path.of(requireOpt(opts, "root-dir"));
                Path outDir = Path.of(requireOpt(opts, "out-dir"));
                String name = requireOpt(opts, "name");
                int days = Integer.parseInt(opts.getOrDefault("days", "1825"));
                var mat = generator.issueIntermediateCa(rootDir, outDir, name, days);
                System.out.println("Issued Factory Intermediate CA: " + name);
                System.out.println("  out_dir:     " + outDir.toAbsolutePath());
                System.out.println("  cert_serial: " + mat.serialHex());
                System.out.println("  sha256:      " + mat.sha256Fingerprint());
            }
            case "issue-device-cert" -> {
                Path interDir = Path.of(requireOpt(opts, "intermediate-dir"));
                Path outDir = Path.of(requireOpt(opts, "out-dir"));
                String serial = requireOpt(opts, "serial");
                String model = requireOpt(opts, "model");
                int days = Integer.parseInt(opts.getOrDefault("days", "3650"));
                var mat = generator.issueDeviceCert(interDir, outDir, serial, model, days);
                System.out.println("Issued Device X.509 Certificate");
                System.out.println("  serial_number: " + serial);
                System.out.println("  model_code:    " + model);
                System.out.println("  cert_serial:   " + mat.serialHex());
                System.out.println("  sha256:        " + mat.sha256Fingerprint());
                System.out.println("  der_bytes:     " + mat.certificate().getEncoded().length);
                System.out.println("  out_dir:       " + outDir.toAbsolutePath());
            }
            case "sign-nonce" -> {
                Path keyPath = Path.of(requireOpt(opts, "key"));
                String nonce = requireOpt(opts, "nonce");
                String signatureBase64 = generator.signNonce(keyPath, nonce);
                System.out.println(signatureBase64);
            }
            default -> {
                System.err.println("Unknown command: " + command);
                printUsage();
                System.exit(1);
            }
        }
    }

    private static Map<String, String> parseOptions(String[] args, int startIdx) {
        Map<String, String> opts = new HashMap<>();
        for (int i = startIdx; i < args.length; i++) {
            String arg = args[i];
            if (!arg.startsWith("--")) {
                throw new IllegalArgumentException("Unexpected argument: " + arg);
            }
            String key = arg.substring(2);
            if (i + 1 >= args.length) {
                throw new IllegalArgumentException("Missing value for option --" + key);
            }
            opts.put(key, args[++i]);
        }
        return opts;
    }

    private static String requireOpt(Map<String, String> opts, String key) {
        String value = opts.get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing required option --" + key);
        }
        return value;
    }

    private static void printUsage() {
        System.out.println("""
                Smarthome Internal 2-Tier PKI CLI (ECDSA P-256)
                Commands:
                  init-root-ca --out-dir <dir> [--cn <name>] [--days 5475]
                  issue-intermediate-ca --root-dir <dir> --out-dir <dir> --name <station_id> [--days 1825]
                  issue-device-cert --intermediate-dir <dir> --out-dir <dir> --serial <sn> --model <model> [--days 3650]
                  sign-nonce --key <device.key.pem> --nonce <nonce>
                """);
    }
}
