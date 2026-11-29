package nl.saxion.e6.recondition.config;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class SecurityConfiguration {
  @Inject
  @ConfigProperty(name = "nl.saxion.e6.recondition.security.admins")
  private String admins;

  public String[] getAdmins() {
    return admins.split("\\s+");
  }
}
