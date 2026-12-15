package vn.edu.hust.smarthome.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hust.smarthome.entity.HomeJoinRequestEntity;
import vn.edu.hust.smarthome.entity.enums.JoinRequestStatus;

import java.util.Optional;

public interface HomeJoinRequestRepository extends JpaRepository<HomeJoinRequestEntity, Long>, JpaSpecificationExecutor<HomeJoinRequestEntity> {

    boolean existsByHomeIdAndUserIdAndStatus(Long homeId, Long userId, JoinRequestStatus status);

    Optional<HomeJoinRequestEntity> findByHomeIdAndUserIdAndStatus(Long homeId, Long userId, JoinRequestStatus status);

    @Query("""
            SELECT jr FROM HomeJoinRequestEntity jr
            JOIN FETCH jr.home
            JOIN FETCH jr.user
            LEFT JOIN FETCH jr.reviewedBy
            WHERE jr.id = :id AND jr.home.id = :homeId
            """)
    Optional<HomeJoinRequestEntity> findDetailByIdAndHomeId(@Param("id") Long id, @Param("homeId") Long homeId);

    @Query("""
            SELECT jr FROM HomeJoinRequestEntity jr
            JOIN FETCH jr.home
            JOIN FETCH jr.user
            LEFT JOIN FETCH jr.reviewedBy
            WHERE jr.id = :id AND jr.user.id = :userId
            """)
    Optional<HomeJoinRequestEntity> findDetailByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);
}
