// notification-service/src/main/java/com/syncvault/notification_service/client/UserServiceClient.java
package com.syncvault.notification_service.client;

import com.syncvault.notification_service.exception.UserServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;

@Component
public class UserServiceClient {

    private final RestClient restClient;
    private final String internalApiSecret;

    public UserServiceClient(
            @Value("${services.user-service.base-url}") String baseUrl,
            @Value("${internal.api.secret}") String internalApiSecret){

        HttpClientSettings timeoutSettings = HttpClientSettings.defaults()
                .withConnectTimeout(Duration.ofSeconds(2))
                .withReadTimeout(Duration.ofSeconds(3));
        ClientHttpRequestFactory requestFactory = ClientHttpRequestFactoryBuilder.jdk()
                .build(timeoutSettings);

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
        this.internalApiSecret = internalApiSecret;
    }

    public String getEmailByUserId(String userId){
        try{
            UserEmailResponse response = restClient.get()
                    .uri("/users/{userId}/email", userId)
                    .header("X-Internal-Api-Key", internalApiSecret)
                    .retrieve()
                    .body(UserEmailResponse.class);

            return response.email();
        }catch(RestClientException ex){
            throw new UserServiceException("Failed to resolve email for userId=" + userId, ex);
        }
    }

    private record UserEmailResponse(String email){}
}