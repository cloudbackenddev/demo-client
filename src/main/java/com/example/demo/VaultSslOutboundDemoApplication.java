package com.example.demo;


import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.ssl.SSLConnectionSocketFactoryBuilder;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.boot.ssl.pem.PemSslStoreBundle;
import org.springframework.boot.ssl.pem.PemSslStoreDetails;
import org.springframework.context.annotation.Bean;
import org.springframework.vault.core.VaultTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

@SpringBootApplication
public class VaultSslOutboundDemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(VaultSslOutboundDemoApplication.class, args);
    }

    @Bean
    @Lazy
    public SslBundle customOutboundBundle(VaultTemplate vaultTemplate) {
        var response = vaultTemplate.read("secret/data/outbound-client");
        
        if (response == null || response.getData() == null) {
            throw new IllegalStateException("Failed to read certificates from Vault");
        }
        
        var secret = response.getData();
        
        @SuppressWarnings("unchecked")
        var dataMap = (java.util.Map<String, Object>) secret.get("data");
        
        if (dataMap == null) {
            throw new IllegalStateException("No data found in Vault secret");
        }

        String certPem = (String) dataMap.get("certificate");
        String keyPem = (String) dataMap.get("private-key");
        String caPem = (String) dataMap.get("ca-certificate");
        
        if (certPem == null || keyPem == null || caPem == null) {
            throw new IllegalStateException("Missing certificate data in Vault. Found: " + dataMap.keySet());
        }

        try {
            var keyStoreDetails = PemSslStoreDetails.forCertificate(certPem)
                    .withPrivateKey(keyPem);

            var trustStoreDetails = PemSslStoreDetails.forCertificate(caPem);

            var pemBundle = new PemSslStoreBundle(keyStoreDetails, trustStoreDetails);

            return SslBundle.of(pemBundle, org.springframework.boot.ssl.SslBundleKey.NONE);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to create SSL bundle from Vault certificates", e);
        }
    }

    @Bean
    RestClient downstreamRestClient(RestClient.Builder builder, SslBundle outboundBundle) {
        try {
            var keyStore = outboundBundle.getStores().getKeyStore();
            var trustStore = outboundBundle.getStores().getTrustStore();
            
            var keyManagerFactory = javax.net.ssl.KeyManagerFactory.getInstance(
                    javax.net.ssl.KeyManagerFactory.getDefaultAlgorithm());
            keyManagerFactory.init(keyStore, "".toCharArray());
            
            var trustManagerFactory = javax.net.ssl.TrustManagerFactory.getInstance(
                    javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm());
            trustManagerFactory.init(trustStore);
            
            var sslContext = javax.net.ssl.SSLContext.getInstance("TLS");
            sslContext.init(keyManagerFactory.getKeyManagers(), 
                          trustManagerFactory.getTrustManagers(), 
                          new java.security.SecureRandom());
            
            var sslSocketFactory = SSLConnectionSocketFactoryBuilder.create()
                    .setSslContext(sslContext)
                    .setHostnameVerifier(org.apache.hc.client5.http.ssl.NoopHostnameVerifier.INSTANCE)
                    .build();
            
            var connectionManager = PoolingHttpClientConnectionManagerBuilder.create()
                    .setSSLSocketFactory(sslSocketFactory)
                    .build();
            var httpClient = HttpClients.custom()
                    .setConnectionManager(connectionManager)
                    .build();
            var requestFactory = new HttpComponentsClientHttpRequestFactory(httpClient);
            
            return builder
                    .requestFactory(requestFactory)
                    .baseUrl("https://localhost:8443")
                    .build();
        } catch (Exception e) {
            throw new RuntimeException("Failed to configure mTLS RestClient", e);
        }
    }

    @Bean
    HttpServiceProxyFactory httpServiceProxyFactory(RestClient downstreamRestClient) {
        return HttpServiceProxyFactory.builderFor(
                        RestClientAdapter.create(downstreamRestClient)
                )
                .build();
    }

    @Bean
    DemoClient httpBinClient(HttpServiceProxyFactory factory) {
        return factory.createClient(DemoClient.class);
    }
}