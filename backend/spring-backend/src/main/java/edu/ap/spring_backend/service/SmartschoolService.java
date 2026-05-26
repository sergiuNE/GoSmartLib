package edu.ap.spring_backend.service;

import edu.ap.spring_backend.dto.SmartschoolUserInfo;
import edu.ap.spring_backend.jpa.User;
import edu.ap.spring_backend.dao.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@Service
public class SmartschoolService {

    @Value("${smartschool.platform}")
    private String platform;

    @Value("${smartschool.oauth.token-path:/OAuth/index/token}")
    private String tokenPath;

    @Value("${smartschool.api.fulluserinfo-path:/Api/V1/fulluserinfo}")
    private String fullUserInfoPath;

    @Value("${smartschool.client-id}")
    private String clientId;

    @Value("${smartschool.client-secret}")
    private String clientSecret;

    private final RestTemplate restTemplate = new RestTemplate();
    private final UserRepository userRepository;

    public SmartschoolService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public SmartschoolUserInfo fetchUserInfo(User user) {

        SmartschoolUserInfo info =
                tryFetchUserInfo(user.getSmartschoolAccessToken());

        if (info != null) {
            return info;
        }

        String newAccessToken =
                refreshAccessToken(user.getSmartschoolRefreshToken());

        if (newAccessToken == null) {
            return null;
        }

        user.setSmartschoolAccessToken(newAccessToken);
        userRepository.save(user);

        return tryFetchUserInfo(newAccessToken);
    }

    private SmartschoolUserInfo tryFetchUserInfo(String accessToken) {
        try {
            String url =
                    "https://" +
                    platform +
                    fullUserInfoPath +
                    "?access_token=" +
                    accessToken;

            SmartschoolUserInfo info =
                    restTemplate.getForObject(url, SmartschoolUserInfo.class);

            if (info != null && info.getUsername() != null) {
                return info;
            }

        } catch (Exception ignored) {
        }

        return null;
    }

    @SuppressWarnings("unchecked")
    private String refreshAccessToken(String refreshToken) {

        try {

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

            MultiValueMap<String, String> form =
                    new LinkedMultiValueMap<>();

            form.add("grant_type", "refresh_token");
            form.add("refresh_token", refreshToken);
            form.add("client_id", clientId);
            form.add("client_secret", clientSecret);

            ResponseEntity<Map<String, Object>> response =
                    restTemplate.postForEntity(
                            "https://" + platform + tokenPath,
                            new HttpEntity<>(form, headers),
                            (Class<Map<String, Object>>) (Class<?>) Map.class
                    );

            if (response.getBody() == null) {
                return null;
            }

            Object token =
                    response.getBody().get("access_token");

            return token != null
                    ? String.valueOf(token)
                    : null;

        } catch (Exception ignored) {
            return null;
        }
    }

    public String getDisplayName(User user) {

        SmartschoolUserInfo info = fetchUserInfo(user);

        if (info == null) {
            return "Gebruiker";
        }

        return info.getName() + " " + info.getSurname();
    }
}