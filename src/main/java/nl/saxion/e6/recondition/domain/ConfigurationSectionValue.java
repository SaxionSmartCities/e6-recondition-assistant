package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

@Entity
@Table(name = "configuration_section_value")
public class ConfigurationSectionValue {

  @Id
  @GeneratedValue(
      strategy = GenerationType.SEQUENCE,
      generator = "configuration_section_value_id_seq")
  @SequenceGenerator(
      name = "configuration_section_value_id_seq",
      sequenceName = "configuration_section_value_id_seq",
      allocationSize = 1)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "configuration_section_id")
  private ConfigurationSection configurationSection;

  @Column(name = "value_json", columnDefinition = "jsonb")
  private String valueJson;

  @Column(name = "value_text")
  private String valueText;

  @Column(name = "value_bool")
  private Boolean valueBool;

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
