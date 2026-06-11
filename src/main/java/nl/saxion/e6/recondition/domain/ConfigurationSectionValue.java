package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

/**
 * Stores a value for a specific configuration section. Values can be stored in different formats
 * (JSON, text, boolean, integer) for flexibility.
 */
@Entity
@Table(name = "configuration_section_value")
public class ConfigurationSectionValue {

  /** Unique identifier for the section value. */
  @Id
  @GeneratedValue(
      strategy = GenerationType.SEQUENCE,
      generator = "configuration_section_value_id_seq")
  @SequenceGenerator(
      name = "configuration_section_value_id_seq",
      sequenceName = "configuration_section_value_id_seq",
      allocationSize = 1)
  private Long id;

  /** The configuration section this value belongs to. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(
      name = "configuration_section_id",
      foreignKey = @ForeignKey(name = "fk_config_section_value_section"))
  private ConfigurationSection configurationSection;

  /** Value stored in JSON format for complex structures. */
  @Column(name = "value_json", columnDefinition = "jsonb")
  private String valueJson;

  /** Value stored as a simple string. */
  @Column(name = "value_text")
  private String valueText;

  /** Value stored as a boolean. */
  @Column(name = "value_bool")
  private Boolean valueBool;

  /** Value stored as an integer. */
  @Column(name = "value_int")
  private Integer valueInt;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public ConfigurationSection getConfigurationSection() {
    return configurationSection;
  }

  public void setConfigurationSection(ConfigurationSection configurationSection) {
    this.configurationSection = configurationSection;
  }

  public String getValueJson() {
    return valueJson;
  }

  public void setValueJson(String valueJson) {
    this.valueJson = valueJson;
  }

  public String getValueText() {
    return valueText;
  }

  public void setValueText(String valueText) {
    this.valueText = valueText;
  }

  public Boolean getValueBool() {
    return valueBool;
  }

  public void setValueBool(Boolean valueBool) {
    this.valueBool = valueBool;
  }

  public Integer getValueInt() {
    return valueInt;
  }

  public void setValueInt(Integer valueInt) {
    this.valueInt = valueInt;
  }
}
