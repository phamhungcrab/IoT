package vn.edu.hust.smarthome.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.hust.smarthome.entity.SecurityAlertEntity;
import vn.edu.hust.smarthome.entity.enums.AlertType;

import java.util.Optional;

public interface SecurityAlertRepository extends JpaRepository<SecurityAlertEntity, Long> {

    Page<SecurityAlertEntity> findByHomeIdOrderByCreatedAtDesc(Long homeId, Pageable pageable);

    Optional<SecurityAlertEntity> findTopByHomeIdAndDeviceIdAndAlertTypeOrderByCreatedAtDesc(
            Long homeId,
            String deviceId,
            AlertType alertType
    );
}
