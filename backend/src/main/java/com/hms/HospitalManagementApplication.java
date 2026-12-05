package com.hms;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
public class HospitalManagementApplication {
    public static void main(String[] args) {
        var application = new SpringApplication(HospitalManagementApplication.class);
        for (String arg : args) if ("--provision-admin".equals(arg) || "--reset-admin-password".equals(arg)) application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }
}
