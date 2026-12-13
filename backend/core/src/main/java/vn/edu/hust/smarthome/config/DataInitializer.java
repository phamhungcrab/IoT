package vn.edu.hust.smarthome.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hust.smarthome.entity.AutomationConfigEntity;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.DeviceLatestStateEntity;
import vn.edu.hust.smarthome.entity.HomeEntity;
import vn.edu.hust.smarthome.entity.HomeMemberEntity;
import vn.edu.hust.smarthome.entity.RoomEntity;
import vn.edu.hust.smarthome.entity.UserEntity;
import vn.edu.hust.smarthome.entity.enums.ConnectionStatus;
import vn.edu.hust.smarthome.entity.enums.DeviceType;
import vn.edu.hust.smarthome.entity.enums.EnvAutomationMode;
import vn.edu.hust.smarthome.entity.enums.HomeRole;
import vn.edu.hust.smarthome.entity.enums.SecurityMode;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.repository.AutomationConfigRepository;
import vn.edu.hust.smarthome.repository.DeviceLatestStateRepository;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.HomeMemberRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.RoomRepository;
import vn.edu.hust.smarthome.repository.UserRepository;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final HomeRepository homeRepository;
    private final HomeMemberRepository homeMemberRepository;
    private final RoomRepository roomRepository;
    private final AutomationConfigRepository automationConfigRepository;
    private final DeviceRepository deviceRepository;
    private final DeviceLatestStateRepository deviceLatestStateRepository;
    private final PasswordEncoder passwordEncoder;
    private final Environment environment;

    @Value("${app.admin.username:admin}")
    private String adminUsername;

    @Value("${app.admin.email:admin@smarthome.local}")
    private String adminEmail;

    @Value("${app.admin.password:Admin@1234}")
    private String adminPassword;

    @Value("${app.seed.demo-enabled:true}")
    private boolean demoSeedEnabled;

    @Value("${app.seed.demo-password:password123}")
    private String demoPassword;

    @Override
    @Transactional
    public void run(String... args) {
        if ("Admin@1234".equals(adminPassword)) {
            log.warn("DEFAULT ADMIN PASSWORD DETECTED!");
            log.warn("Set ADMIN_PASSWORD env var before going to prod!");

            boolean isProdProfile = Arrays.asList(environment.getActiveProfiles()).contains("prod");
            if (isProdProfile) {
                throw new IllegalStateException(
                        "Default admin password in production! Set ADMIN_PASSWORD environment variable."
                );
            }
        }

        if (!userRepository.existsByUsername(adminUsername) && !userRepository.existsByEmail(adminEmail)) {
            UserEntity admin = UserEntity.builder()
                    .username(adminUsername)
                    .email(adminEmail)
                    .passwordHash(passwordEncoder.encode(adminPassword))
                    .fullName("Quản Trị Viên Hệ Thống")
                    .systemRole(SystemRole.ROLE_ADMIN)
                    .isActive(Boolean.TRUE)
                    .build();
            userRepository.save(admin);
            log.info("Admin user created: {}", adminEmail);
        }

        if (!demoSeedEnabled) {
            return;
        }

        UserEntity owner = userRepository.findByUsername("owner")
                .orElseGet(() -> userRepository.save(UserEntity.builder()
                        .username("owner")
                        .email("owner@smarthome.local")
                        .passwordHash(passwordEncoder.encode(demoPassword))
                        .fullName("Chủ Nhà (Nhóm 9)")
                        .systemRole(SystemRole.ROLE_USER)
                        .isActive(Boolean.TRUE)
                        .build()));

        UserEntity member = userRepository.findByUsername("member")
                .orElseGet(() -> userRepository.save(UserEntity.builder()
                        .username("member")
                        .email("member@smarthome.local")
                        .passwordHash(passwordEncoder.encode(demoPassword))
                        .fullName("Thành Viên Gia Đình")
                        .systemRole(SystemRole.ROLE_USER)
                        .isActive(Boolean.TRUE)
                        .build()));

        List<HomeEntity> ownerHomes = homeRepository.findByOwnerId(owner.getId());
        HomeEntity home = ownerHomes.isEmpty()
                ? homeRepository.save(HomeEntity.builder()
                        .name("Nhà Nhóm 9 - HUST")
                        .address("Tòa nhà B1 - Đại học Bách Khoa Hà Nội")
                        .owner(owner)
                        .build())
                : ownerHomes.get(0);

        if (homeMemberRepository.findByHomeIdAndUserId(home.getId(), owner.getId()).isEmpty()) {
            homeMemberRepository.save(HomeMemberEntity.builder()
                    .home(home)
                    .user(owner)
                    .homeRole(HomeRole.OWNER)
                    .build());
        }

        if (homeMemberRepository.findByHomeIdAndUserId(home.getId(), member.getId()).isEmpty()) {
            homeMemberRepository.save(HomeMemberEntity.builder()
                    .home(home)
                    .user(member)
                    .homeRole(HomeRole.MEMBER)
                    .build());
        }

        if (automationConfigRepository.findByHomeId(home.getId()).isEmpty()) {
            automationConfigRepository.save(AutomationConfigEntity.builder()
                    .home(home)
                    .securityMode(SecurityMode.HOME)
                    .envAutomationMode(EnvAutomationMode.AUTO)
                    .tempHighThreshold(30.0)
                    .tempLowThreshold(28.0)
                    .lightLowThreshold(100.0)
                    .lightHighThreshold(150.0)
                    .telemetryIntervalSec(5)
                    .updatedBy(owner)
                    .build());
        }

        List<RoomEntity> existingRooms = roomRepository.findByHomeIdOrderByIdAsc(home.getId());
        RoomEntity livingRoom;
        RoomEntity entrance;
        if (existingRooms.isEmpty()) {
            livingRoom = roomRepository.save(RoomEntity.builder()
                    .home(home)
                    .name("Phòng Khách")
                    .description("Khu vực đặt Node A (Môi trường & Tiện nghi)")
                    .build());
            entrance = roomRepository.save(RoomEntity.builder()
                    .home(home)
                    .name("Cửa Ra Vào")
                    .description("Khu vực đặt Node B (An ninh & Giám sát)")
                    .build());
        } else {
            livingRoom = existingRooms.get(0);
            entrance = existingRooms.size() > 1 ? existingRooms.get(1) : existingRooms.get(0);
        }

        seedDeviceIfMissing(
                "node-a",
                home,
                livingRoom,
                "ESP32 Node A - Môi trường",
                "00000000-0000-0000-0000-00000000000a",
                "node-a",
                DeviceType.ENVIRONMENT
        );

        seedDeviceIfMissing(
                "node-b",
                home,
                entrance,
                "ESP32 Node B - An ninh",
                "00000000-0000-0000-0000-00000000000b",
                "node-b",
                DeviceType.SECURITY
        );
    }

    private void seedDeviceIfMissing(
            String id,
            HomeEntity home,
            RoomEntity room,
            String name,
            String tbDeviceId,
            String tbDeviceName,
            DeviceType deviceType
    ) {
        if (deviceRepository.existsById(id)) {
            return;
        }
        DeviceEntity device = deviceRepository.saveAndFlush(DeviceEntity.builder()
                .id(id)
                .home(home)
                .room(room)
                .name(name)
                .tbDeviceId(tbDeviceId)
                .tbDeviceName(tbDeviceName)
                .deviceType(deviceType)
                .connectionStatus(ConnectionStatus.OFFLINE)
                .clientAttributes(new HashMap<>())
                .build());

        deviceLatestStateRepository.save(DeviceLatestStateEntity.builder()
                .device(device)
                .telemetryJson(new HashMap<>())
                .build());
    }
}
