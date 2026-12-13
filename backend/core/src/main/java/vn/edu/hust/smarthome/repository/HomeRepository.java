package vn.edu.hust.smarthome.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hust.smarthome.entity.HomeEntity;

import java.util.List;

public interface HomeRepository extends JpaRepository<HomeEntity, Long> {

    List<HomeEntity> findByOwnerId(Long ownerId);

    @Query("SELECT h FROM HomeEntity h WHERE EXISTS (SELECT 1 FROM HomeMemberEntity hm WHERE hm.home = h AND hm.user.id = :userId) ORDER BY h.id ASC")
    List<HomeEntity> findAllByMemberUserId(@Param("userId") Long userId);
}
