package ru.yandex.practicum.gateway.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "app.security")
public record SecurityUsersProperties(List<UserProperties> users) {

    public SecurityUsersProperties {
        users = users == null ? List.of() : List.copyOf(users);
    }

    public record UserProperties(String username, String password, List<String> roles) {

        public UserProperties {
            roles = roles == null ? List.of() : List.copyOf(roles);
        }
    }
}
