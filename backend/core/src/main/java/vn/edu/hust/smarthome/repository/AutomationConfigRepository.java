package vn.edu.hust.smarthome.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.hust.smarthome.entity.AutomationConfigEntity;

import java.util.Optional;

public interface AutomationConfigRepository extends JpaRepository<AutomationConfigEntity, Long> {

    Optional<AutomationConfigEntity> findByHomeId(Long homeId);
}
