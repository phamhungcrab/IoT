package vn.edu.hust.smarthome.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hust.smarthome.entity.HomeMemberEntity;
import vn.edu.hust.smarthome.entity.enums.HomeRole;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface HomeMemberRepository extends JpaRepository<HomeMemberEntity, Long> {

    Optional<HomeMemberEntity> findByHomeIdAndUserId(Long homeId, Long userId);

    List<HomeMemberEntity> findByHomeId(Long homeId);

    @Query("SELECT hm FROM HomeMemberEntity hm JOIN FETCH hm.user WHERE hm.home.id = :homeId ORDER BY hm.joinedAt ASC, hm.id ASC")
    List<HomeMemberEntity> findByHomeIdWithUser(@Param("homeId") Long homeId);

    @Query("SELECT hm FROM HomeMemberEntity hm JOIN FETCH hm.home WHERE hm.user.id = :userId ORDER BY hm.home.id ASC")
    List<HomeMemberEntity> findByUserId(@Param("userId") Long userId);

    @Query("SELECT hm FROM HomeMemberEntity hm JOIN FETCH hm.home WHERE hm.user.id IN :userIds ORDER BY hm.home.id ASC")
    List<HomeMemberEntity> findByUserIdInWithHome(@Param("userIds") Collection<Long> userIds);

    boolean existsByHomeIdAndUserId(Long homeId, Long userId);

    boolean existsByUserId(Long userId);

    long countByHomeId(Long homeId);

    long countByHomeIdAndHomeRole(Long homeId, HomeRole homeRole);

    List<HomeMemberEntity> findByHomeIdAndHomeRoleOrderByJoinedAtAscIdAsc(Long homeId, HomeRole homeRole);

    boolean existsByHomeIdAndUserIdAndHomeRoleIn(Long homeId, Long userId, Collection<HomeRole> roles);
}
