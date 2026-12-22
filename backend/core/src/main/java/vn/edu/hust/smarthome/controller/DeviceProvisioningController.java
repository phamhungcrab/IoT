package vn.edu.hust.smarthome.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.util.WebUtils;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.common.api.response.ApiResponse;
import vn.edu.hust.smarthome.common.i18n.I18nMessages;
import vn.edu.hust.smarthome.config.OpenApiConfig;
import vn.edu.hust.smarthome.dto.device.ProvisionChallengeRequest;
import vn.edu.hust.smarthome.dto.device.ProvisionChallengeResponse;
import vn.edu.hust.smarthome.dto.device.ProvisionedDeviceCredentialsResponse;
import vn.edu.hust.smarthome.dto.device.RegisterX509DeviceRequest;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.device.DeviceProvisioningService;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/smarthome/api/v1/homes/{homeId}/devices")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Device Provisioning", description = "API xác thực thiết bị phần cứng bằng X.509 PKI 2 tầng và cấp phát ThingsBoard Access Token")
public class DeviceProvisioningController {

    private static final int MAX_PART_BYTES = 32_768;

    private final DeviceProvisioningService deviceProvisioningService;
    private final Validator validator;

    @Autowired
    public DeviceProvisioningController(
            DeviceProvisioningService deviceProvisioningService,
            Validator validator
    ) {
        this.deviceProvisioningService = deviceProvisioningService;
        this.validator = validator;
    }

    public DeviceProvisioningController(DeviceProvisioningService deviceProvisioningService) {
        this(deviceProvisioningService, Validation.buildDefaultValidatorFactory().getValidator());
    }

    @PostMapping("/provision-challenge")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageHome(principal, #homeId)")
    @Operation(summary = "Xin nonce thử thách để thiết bị ký Proof-of-Possession (ROLE_ADMIN / Home ADMIN)")
    public ResponseEntity<ApiResponse<ProvisionChallengeResponse>> createChallenge(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId,
            @Valid @RequestBody ProvisionChallengeRequest request
    ) {
        ProvisionChallengeResponse response = deviceProvisioningService.createChallenge(currentUser, homeId, request);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("device.provision.challenge_success"), response));
    }

    @PostMapping(value = "/register-x509", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageHome(principal, #homeId)")
    @Operation(summary = "Xác thực chuỗi X.509 2 tầng + chữ ký ECDSA và cấp phát ThingsBoard ACCESS_TOKEN (JSON)")
    public ResponseEntity<ApiResponse<ProvisionedDeviceCredentialsResponse>> registerX509Json(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId,
            @Valid @RequestBody RegisterX509DeviceRequest request
    ) {
        return executeRegisterX509(currentUser, homeId, request);
    }

    @PostMapping(
            value = "/register-x509",
            consumes = {MediaType.MULTIPART_FORM_DATA_VALUE, MediaType.APPLICATION_FORM_URLENCODED_VALUE}
    )
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageHome(principal, #homeId)")
    @Operation(
            summary = "Xác thực chuỗi X.509 2 tầng + chữ ký ECDSA và cấp phát ThingsBoard ACCESS_TOKEN (form-data / x-www-form-urlencoded)",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = {
                            @Content(
                                    mediaType = MediaType.MULTIPART_FORM_DATA_VALUE,
                                    schema = @Schema(implementation = RegisterX509DeviceRequest.class)
                            ),
                            @Content(
                                    mediaType = MediaType.APPLICATION_FORM_URLENCODED_VALUE,
                                    schema = @Schema(implementation = RegisterX509DeviceRequest.class)
                            )
                    }
            )
    )
    public ResponseEntity<ApiResponse<ProvisionedDeviceCredentialsResponse>> registerX509Form(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId,
            HttpServletRequest servletRequest
    ) throws IOException {
        RegisterX509DeviceRequest request = extractAndValidateFormRequest(servletRequest);
        return executeRegisterX509(currentUser, homeId, request);
    }

    private ResponseEntity<ApiResponse<ProvisionedDeviceCredentialsResponse>> executeRegisterX509(
            UserPrincipal currentUser,
            Long homeId,
            RegisterX509DeviceRequest request
    ) {
        ProvisionedDeviceCredentialsResponse response =
                deviceProvisioningService.registerDeviceX509(currentUser, homeId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        I18nMessages.msg("device.provision.register_success"),
                        response,
                        HttpStatus.CREATED
                ));
    }

    private RegisterX509DeviceRequest extractAndValidateFormRequest(HttpServletRequest servletRequest)
            throws IOException {
        Map<String, String> fallbackParams = readUrlEncodedFallbackIfEmpty(servletRequest);

        String deviceName = resolveTextField(servletRequest, fallbackParams, "device_name");
        String roomIdStr = resolveTextField(servletRequest, fallbackParams, "room_id");
        Long roomId = null;
        if (roomIdStr != null && !roomIdStr.isBlank()) {
            try {
                roomId = Long.valueOf(roomIdStr.trim());
            } catch (NumberFormatException ex) {
                throw new BadRequestException("error.type_mismatch", "room_id");
            }
        }

        String nonce = resolveTextField(servletRequest, fallbackParams, "nonce");
        String deviceCert = resolveCertOrSigField(servletRequest, fallbackParams, "device_cert", false);
        String intermediateCert = resolveCertOrSigField(servletRequest, fallbackParams, "intermediate_cert", false);
        String signature = resolveCertOrSigField(servletRequest, fallbackParams, "signature", true);

        RegisterX509DeviceRequest request = RegisterX509DeviceRequest.builder()
                .deviceName(deviceName)
                .roomId(roomId)
                .nonce(nonce)
                .deviceCert(deviceCert)
                .intermediateCert(intermediateCert)
                .signature(signature)
                .build();

        Set<ConstraintViolation<RegisterX509DeviceRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        return request;
    }

    private Map<String, String> readUrlEncodedFallbackIfEmpty(HttpServletRequest servletRequest) throws IOException {
        if (!servletRequest.getParameterMap().isEmpty()) {
            return Map.of();
        }
        String contentType = servletRequest.getContentType();
        if (contentType == null
                || !contentType.toLowerCase(Locale.ROOT).startsWith(MediaType.APPLICATION_FORM_URLENCODED_VALUE)) {
            return Map.of();
        }
        byte[] raw = readBounded(servletRequest.getInputStream(), MAX_PART_BYTES * 2);
        if (raw.length == 0) {
            return Map.of();
        }
        String body = new String(raw, StandardCharsets.UTF_8);
        Map<String, String> parsed = new HashMap<>();
        for (String pair : body.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eqIdx = pair.indexOf('=');
            String key = URLDecoder.decode(eqIdx >= 0 ? pair.substring(0, eqIdx) : pair, StandardCharsets.UTF_8);
            String value = eqIdx >= 0 ? URLDecoder.decode(pair.substring(eqIdx + 1), StandardCharsets.UTF_8) : "";
            parsed.putIfAbsent(key, value);
        }
        return parsed;
    }

    private String resolveTextField(
            HttpServletRequest servletRequest,
            Map<String, String> fallbackParams,
            String key
    ) throws IOException {
        String param = servletRequest.getParameter(key);
        if (param != null) {
            return param;
        }
        if (fallbackParams.containsKey(key)) {
            return fallbackParams.get(key);
        }
        byte[] partBytes = readMultipartFieldBytes(servletRequest, key);
        if (partBytes == null) {
            return null;
        }
        return new String(partBytes, StandardCharsets.UTF_8);
    }

    private String resolveCertOrSigField(
            HttpServletRequest servletRequest,
            Map<String, String> fallbackParams,
            String key,
            boolean isSignature
    ) throws IOException {
        MultipartHttpServletRequest mpReq = WebUtils.getNativeRequest(servletRequest, MultipartHttpServletRequest.class);
        if (mpReq != null) {
            MultipartFile file = mpReq.getFile(key);
            if (file != null && !file.isEmpty()) {
                if (file.getSize() > MAX_PART_BYTES) {
                    throw new BadRequestException("pki.error.invalid_certificate_format");
                }
                return encodeBinaryOrTextPayload(file.getBytes(), isSignature);
            }
        }

        String param = servletRequest.getParameter(key);
        if (param != null) {
            return param;
        }
        if (fallbackParams.containsKey(key)) {
            return fallbackParams.get(key);
        }

        byte[] partBytes = readMultipartFieldBytes(servletRequest, key);
        if (partBytes == null || partBytes.length == 0) {
            return null;
        }
        return encodeBinaryOrTextPayload(partBytes, isSignature);
    }

    private byte[] readMultipartFieldBytes(HttpServletRequest servletRequest, String key) throws IOException {
        String contentType = servletRequest.getContentType();
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("multipart/")) {
            return null;
        }
        MultipartHttpServletRequest mpReq = WebUtils.getNativeRequest(servletRequest, MultipartHttpServletRequest.class);
        if (mpReq != null) {
            MultipartFile file = mpReq.getFile(key);
            if (file != null) {
                if (file.getSize() > MAX_PART_BYTES) {
                    throw new BadRequestException("pki.error.invalid_certificate_format");
                }
                return file.getBytes();
            }
        }
        try {
            Part part = servletRequest.getPart(key);
            if (part == null) {
                return null;
            }
            if (part.getSize() > MAX_PART_BYTES) {
                throw new BadRequestException("pki.error.invalid_certificate_format");
            }
            return readBounded(part.getInputStream(), MAX_PART_BYTES);
        } catch (ServletException ex) {
            return null;
        }
    }

    private byte[] readBounded(InputStream is, int maxBytes) throws IOException {
        byte[] bytes = is.readNBytes(maxBytes + 1);
        if (bytes.length > maxBytes) {
            throw new BadRequestException("pki.error.invalid_certificate_format");
        }
        return bytes;
    }

    private String encodeBinaryOrTextPayload(byte[] bytes, boolean isSignature) {
        if ((!isSignature || bytes.length != 64) && isPrintableAsciiText(bytes)) {
            return new String(bytes, StandardCharsets.UTF_8).trim();
        }
        return Base64.getEncoder().encodeToString(bytes);
    }

    private boolean isPrintableAsciiText(byte[] bytes) {
        for (byte b : bytes) {
            int unsigned = b & 0xFF;
            boolean allowedWhitespace = (unsigned == '\r' || unsigned == '\n' || unsigned == '\t');
            boolean printableAscii = (unsigned >= 0x20 && unsigned <= 0x7E);
            if (!allowedWhitespace && !printableAscii) {
                return false;
            }
        }
        return true;
    }
}
