package vn.edu.hust.smarthome.dto.ota;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hust.smarthome.entity.enums.DeviceType;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OtaPackageUploadResponse {

    @JsonProperty("ota_package_id")
    private String otaPackageId;

    @JsonProperty("device_profile_id")
    private String deviceProfileId;

    @JsonProperty("model_code")
    private String modelCode;

    @JsonProperty("device_type")
    private DeviceType deviceType;

    @JsonProperty("title")
    private String title;

    @JsonProperty("version")
    private String version;

    @JsonProperty("tag")
    private String tag;

    @JsonProperty("file_name")
    private String fileName;

    @JsonProperty("data_size")
    private long dataSize;

    @JsonProperty("checksum_algorithm")
    private String checksumAlgorithm;

    @JsonProperty("checksum_sha256")
    private String checksumSha256;

    @JsonProperty("manifest_hash")
    private String manifestHash;

    @JsonProperty("release_notes")
    private String releaseNotes;

    @JsonProperty("created_at")
    private Instant createdAt;
}
