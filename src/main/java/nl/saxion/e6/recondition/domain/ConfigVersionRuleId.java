package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class ConfigVersionRuleId implements Serializable {

  @Column(name = "configuration_version_id")
  private Long configurationVersionId;

  @Column(name = "definition_id")
  private Long definitionId;

  public ConfigVersionRuleId() {}

  public ConfigVersionRuleId(Long configurationVersionId, Long definitionId) {
    this.configurationVersionId = configurationVersionId;
    this.definitionId = definitionId;
  }

  public Long getConfigurationVersionId() {
    return configurationVersionId;
  }

  public void setConfigurationVersionId(Long configurationVersionId) {
    this.configurationVersionId = configurationVersionId;
  }

  public Long getDefinitionId() {
    return definitionId;
  }

  public void setDefinitionId(Long definitionId) {
    this.definitionId = definitionId;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    ConfigVersionRuleId that = (ConfigVersionRuleId) o;
    return Objects.equals(configurationVersionId, that.configurationVersionId)
        && Objects.equals(definitionId, that.definitionId);
  }

  @Override
  public int hashCode() {
    return Objects.hash(configurationVersionId, definitionId);
  }
}
