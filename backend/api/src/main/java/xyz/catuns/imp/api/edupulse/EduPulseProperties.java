package xyz.catuns.imp.api.edupulse;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * EduPulse's sign-in: the Auth0 tenant and API whose tokens open {@code /edupulse/prep}, and nothing else in IMS.
 *
 * @param issuer    the tenant, ending with a slash; empty closes the endpoint
 * @param audience  the EduPulse API's identifier
 * @param jwkSetUri the tenant's keys; under the issuer when empty
 */
@ConfigurationProperties("ims.edupulse")
record EduPulseProperties(String issuer, String audience, String jwkSetUri) {

    EduPulseProperties {
        if (StringUtils.hasText(issuer) && !StringUtils.hasText(audience)) {
            throw new IllegalArgumentException("ims.edupulse.audience is required with ims.edupulse.issuer");
        }
        jwkSetUri = StringUtils.hasText(jwkSetUri) ? jwkSetUri : issuer + ".well-known/jwks.json";
    }

    boolean enabled() {
        return StringUtils.hasText(issuer);
    }
}
