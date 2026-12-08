package nl.saxion.e6.recondition.domain.entity;

import jakarta.enterprise.inject.Vetoed;
import jakarta.persistence.Cacheable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A reusable characteristic describing a potential device risk. */
@Entity
@Table(name = "risk_characteristic")
@Vetoed
@SequenceGenerator(
    name = "risk_characteristic_id_seq",
    sequenceName = "risk_characteristic_id_seq",
    allocationSize = 1,
    initialValue = 1)
@Cacheable(true)
public class RiskCharacteristic extends AbstractIdentifiable<Long> {
  /** Database identifier for the characteristic. */
  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "risk_characteristic_id_seq")
  private Long id;

  /** Unique code for the characteristic. */
  @NotNull
  @Size(max = 32)
  @Column(name = "code", nullable = false, unique = true, length = 32)
  private String code;

  /** Description of the characteristic. */
  @NotNull
  @Size(max = 255)
  @Column(name = "characteristic", nullable = false, length = 255)
  private String characteristic;

  /** Potential hazard associated with the characteristic. */
  @Size(max = 255)
  @Column(name = "potential_hazard", length = 255)
  private String potentialHazard;

  /** Example illustrating the characteristic. */
  @Size(max = 255)
  @Column(name = "example", length = 255)
  private String example;

  @Override
  public Long getId() {
    return id;
  }

  @Override
  public void setId(Long id) {
    this.id = id;
  }

  public String getCode() {
    return code;
  }

  public void setCode(String code) {
    this.code = code;
  }

  public String getCharacteristic() {
    return characteristic;
  }

  public void setCharacteristic(String characteristic) {
    this.characteristic = characteristic;
  }

  public String getPotentialHazard() {
    return potentialHazard;
  }

  public void setPotentialHazard(String potentialHazard) {
    this.potentialHazard = potentialHazard;
  }

  public String getExample() {
    return example;
  }

  public void setExample(String example) {
    this.example = example;
  }
}