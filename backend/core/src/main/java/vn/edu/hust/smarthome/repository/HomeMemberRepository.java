package vn.edu.hust.smarthome.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.hust.smarthome.entity.HomeMemberEntity;
import vn.edu.hust.smarthome.entity.enums.HomeRole;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface HomeMemberRepository extends JpaRepository<HomeMemberEntity, Long> {

    Optional<HomeMemberEntity> findByHomeIdAndUserId(Long homeId, Long userId);

    List<HomeMemberEntity> findByHomeId(Long homeId);

    List<HomeMemberEntity> findByUserId(Long userId);

    boolean existsByHomeIdAndUserIdAndHomeRoleIn(Long homeId, Long userId, Collection<HomeRole> roles);
}
