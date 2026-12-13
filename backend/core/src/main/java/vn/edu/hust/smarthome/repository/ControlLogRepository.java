package vn.edu.hust.smarthome.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.hust.smarthome.entity.ControlLogEntity;

public interface ControlLogRepository extends JpaRepository<ControlLogEntity, Long> {

    Page<ControlLogEntity> findByDeviceIdOrderByCreatedAtDesc(String deviceId, Pageable pageable);
}
