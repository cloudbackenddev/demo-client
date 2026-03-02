package com.example.demo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
@ExtendWith(VaultSslOutboundIntegrationTest.VaultInitializer.class)
@SpringBootTest
class VaultSslOutboundIntegrationTest {

    @Container
    static GenericContainer<?> vaultContainer = new GenericContainer<>("hashicorp/vault:latest")
            .withEnv("VAULT_ADDR", "http://0.0.0.0:8200")
            .withEnv("VAULT_DEV_ROOT_TOKEN_ID", "root")
            .withEnv("VAULT_DEV_LISTEN_ADDRESS", "0.0.0.0:8200")
            .withExposedPorts(8200)
            .withCommand("server", "-dev")
            .waitingFor(Wait.forLogMessage(".*Vault server started.*", 1));

    @Autowired
    private DemoClient demoClient;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        String vaultAddress = "http://" + vaultContainer.getHost() + ":" + vaultContainer.getMappedPort(8200);
        registry.add("spring.cloud.vault.uri", () -> vaultAddress);
        registry.add("spring.cloud.vault.token", () -> "root");
        registry.add("spring.cloud.vault.kv.enabled", () -> "true");
        registry.add("spring.cloud.vault.kv.backend", () -> "secret");
    }

    // Initialize Vault after container starts but before tests
    static class VaultInitializer implements BeforeAllCallback {
        @Override
        public void beforeAll(ExtensionContext context) throws Exception {
            Path certsJsonPath = Path.of("certs.json").toAbsolutePath();
            
            vaultContainer.copyFileToContainer(
                    org.testcontainers.utility.MountableFile.forHostPath(certsJsonPath),
                    "/tmp/certs.json"
            );
            
            var putResult = vaultContainer.execInContainer(
                    "sh", "-c",
                    "VAULT_TOKEN=root vault kv put secret/outbound-client @/tmp/certs.json"
            );
            
            if (putResult.getExitCode() != 0) {
                throw new RuntimeException("Failed to write secret to Vault: " + putResult.getStderr());
            }
        }
    }

    @Test
    void testCertificatesAreCachedAfterVaultStops() throws Exception {
        // Verify the app can call provider service with mTLS while Vault is running
        String response1 = demoClient.getSecureData();
        assertNotNull(response1);
        assertTrue(response1.contains("Mutual TLS Success"));

        // Stop Vault container to simulate Vault going down
        vaultContainer.stop();

        // Verify the app still works with cached certificates
        String response2 = demoClient.getSecureData();
        assertNotNull(response2);
        assertTrue(response2.contains("Mutual TLS Success"));
    }
}