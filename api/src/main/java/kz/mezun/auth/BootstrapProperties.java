package kz.mezun.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("mezun.bootstrap")
record BootstrapProperties(
    String organizationName, String organizationDomain, String superAdminEmail) {}
