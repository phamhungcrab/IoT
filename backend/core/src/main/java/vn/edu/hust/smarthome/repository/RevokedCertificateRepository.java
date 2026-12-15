package vn.edu.hust.smarthome.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.hust.smarthome.entity.RevokedCertificateEntity;

import java.util.Collection;
import java.util.List;

public interface RevokedCertificateRepository extends JpaRepository<RevokedCertificateEntity, String> {

    List<RevokedCertificateEntity> findByCertSerialNumberIn(Collection<String> certSerialNumbers);

    boolean existsByDeviceSerialNumber(String deviceSerialNumber);

    Page<RevokedCertificateEntity> findAllByOrderByRevokedAtDesc(Pageable pageable);
}
