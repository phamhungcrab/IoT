package vn.edu.hust.smarthome.dto.home;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateHomeRequest {

    @JsonProperty("name")
    @Size(max = 120)
    private String name;

    @JsonProperty("address")
    @Size(max = 255)
    private String address;

    @JsonProperty("tb_customer_id")
    @Size(max = 64)
    private String tbCustomerId;

    @JsonProperty("admin_user_id")
    private Long adminUserId;
}
