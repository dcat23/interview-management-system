package xyz.catuns.imp.api.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;
import xyz.catuns.spring.jwt.core.key.JwtKeys;
import xyz.catuns.spring.jwt.core.key.PemKeys;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;

/**
 * IMS signs its tokens with an RSA key, so other services (the question bank first) can verify
 * them from {@code /.well-known/jwks.json} without sharing a secret.
 * <p>
 * The key is PEM text in {@code JWT_PRIVATE_KEY} (an env var holds it more easily than the file
 * path {@code jwt.keys.private-key} wants); the public key is derived from it. Where
 * {@code ims.jwt.ephemeral-key} is true (dev, local, docker and test profiles) and no key is set,
 * a fresh key is generated at startup: tokens then stop verifying on restart, which is fine there
 * but never in production, so production refuses to start without a key.
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
class JwtKeyConfig {

    @Bean
    JwtKeys jwtKeys(@Value("${ims.jwt.private-key:}") String privateKey,
                    @Value("${ims.jwt.key-id:ims-1}") String keyId,
                    @Value("${ims.jwt.ephemeral-key:false}") boolean ephemeralAllowed) {
        if (StringUtils.hasText(privateKey)) {
            return JwtKeys.keyPair(PemKeys.keyPair(privateKey, null), keyId);
        }
        if (!ephemeralAllowed) {
            throw new IllegalStateException(
                    "Set JWT_PRIVATE_KEY to the PEM of IMS's RSA signing key (ims.jwt.private-key)");
        }
        log.warn("No JWT_PRIVATE_KEY: signing with a key generated at startup; tokens will not survive a restart");
        return JwtKeys.keyPair(generateRsaKey(), "ephemeral");
    }

    private static KeyPair generateRsaKey() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
