package nl.saxion.e6.recondition.domain.support;

import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Transient;
import java.io.Serializable;

/**
 * Abstract base class for entities. Allows parameterization of id type and implements {@link
 * #equals(Object)} and {@link #hashCode()} based on that id.
 *
 * @see <a
 *     href="https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/">...</a>
 * @param <PK> the type of the identifier.
 */
@MappedSuperclass
public abstract class AbstractIdentifiable<PK extends Serializable> implements Identifiable<PK> {

  /**
   * Sets the id of the entity.
   *
   * @param id the id to set
   */
  public abstract void setId(PK id);

  /**
   * Must be {@link Transient} in order to ensure that no JPA provider complains because of a
   * missing setter.
   */
  @Transient
  @Override
  public boolean isNew() {
    return null == getId();
  }

  @Override
  public String toString() {
    return String.format("Entity %s with id: %s", this.getClass().getName(), getId());
  }

  @Override
  public boolean equals(Object obj) {

    if (null == obj) {
      return false;
    }

    if (this == obj) {
      return true;
    }
    if (!(obj instanceof AbstractIdentifiable<?> that)) {
      return false;
    }

    return this.getId() != null && this.getId().equals(that.getId());
  }

  @Override
  public int hashCode() {
    return getClass().hashCode();
  }
}
