package spring.db.dbisolationlevel.support;

import org.springframework.test.context.ActiveProfilesResolver;

public class ProfileBasedActiveProfilesResolver implements ActiveProfilesResolver {

    private static final String DEFAULT_PROFILE = "test";
    private static final String PROFILE_PROPERTY = "it.profile";

    @Override
    public String[] resolve(Class<?> testClass) {
        String profile = System.getProperty(PROFILE_PROPERTY);
        if (profile == null || profile.isBlank()) {
            return new String[] {DEFAULT_PROFILE};
        }
        return new String[] {profile};
    }
}
