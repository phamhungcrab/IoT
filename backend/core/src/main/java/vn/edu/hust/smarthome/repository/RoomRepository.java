package vn.edu.hust.smarthome.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import vn.edu.hust.smarthome.entity.RoomEntity;

import java.util.List;
import java.util.Optional;

public interface RoomRepository extends JpaRepository<RoomEntity, Long>, JpaSpecificationExecutor<RoomEntity> {

    List<RoomEntity> findByHomeIdOrderByIdAsc(Long homeId);

    long countByHomeId(Long homeId);

    Optional<RoomEntity> findByIdAndHomeId(Long id, Long homeId);

    boolean existsByHomeIdAndNameIgnoreCase(Long homeId, String name);

    boolean existsByHomeIdAndNameIgnoreCaseAndIdNot(Long homeId, String name, Long id);
}
