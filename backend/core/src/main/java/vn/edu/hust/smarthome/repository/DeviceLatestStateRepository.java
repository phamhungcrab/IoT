package vn.edu.hust.smarthome.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.hust.smarthome.entity.DeviceLatestStateEntity;

import java.util.Collection;
import java.util.List;

public interface DeviceLatestStateRepository extends JpaRepository<DeviceLatestStateEntity, String> {

    List<DeviceLatestStateEntity> findByDeviceIdIn(Collection<String> deviceIds);
}
