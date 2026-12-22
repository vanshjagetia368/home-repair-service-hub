package edu.sst.homerepairservicehub;

import edu.sst.homerepairservicehub.entity.Account;
import edu.sst.homerepairservicehub.entity.CustomerProfile;
import edu.sst.homerepairservicehub.entity.Role;
import edu.sst.homerepairservicehub.repository.AccountRepository;
import edu.sst.homerepairservicehub.repository.CustomerProfileRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PersistenceRestartTest {
    @Test
    void profileDataRemainsAvailableAfterApplicationContextRestart() throws Exception {
        String databaseName = "restart-" + UUID.randomUUID();
        String jdbcUrl = "jdbc:h2:file:./target/" + databaseName + ";MODE=PostgreSQL;DB_CLOSE_ON_EXIT=FALSE";
        String email = databaseName + "@example.test";
        Path databaseFile = Path.of("target", databaseName + ".mv.db");

        try {
            try (ConfigurableApplicationContext firstRun = startApplication(jdbcUrl)) {
                Account account = new Account();
                account.setEmail(email);
                account.setPasswordHash("test-password-hash");
                account.setRole(Role.CUSTOMER);
                account = firstRun.getBean(AccountRepository.class).save(account);

                CustomerProfile profile = new CustomerProfile();
                profile.setName("Persistent Customer");
                profile.setEmail(email);
                profile.setDescription("North District");
                profile.setTags(new ArrayList<>(java.util.List.of("north-district")));
                profile.setAccount(account);
                firstRun.getBean(CustomerProfileRepository.class).save(profile);
            }

            try (ConfigurableApplicationContext restartedRun = startApplication(jdbcUrl)) {
                assertEquals(1, restartedRun.getBean(AccountRepository.class).count());
                assertEquals("Persistent Customer",
                        restartedRun.getBean(CustomerProfileRepository.class)
                                .findByEmailIgnoreCase(email).orElseThrow().getName());
            }
        } finally {
            Files.deleteIfExists(databaseFile);
            Files.deleteIfExists(Path.of("target", databaseName + ".trace.db"));
        }
    }

    private ConfigurableApplicationContext startApplication(String jdbcUrl) {
        return new SpringApplicationBuilder(HomeRepairServiceHubApplication.class)
                .profiles("test")
                .web(WebApplicationType.SERVLET)
                .run(
                        "--spring.datasource.url=" + jdbcUrl,
                        "--spring.jpa.hibernate.ddl-auto=update",
                        "--spring.jpa.open-in-view=false",
                        "--server.port=0"
                );
    }
}
