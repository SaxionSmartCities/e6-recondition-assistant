package nl.saxion.e6.recondition.domain.support;

/** Simple interface for entities. */
public interface Identifiable<ID> {

  /**
   * Returns the id of the entity.
   *
   * @return the id. Can be null.
   */
  ID getId();

  /**
   * Returns if the {@code Persistable} is new or was persisted already.
   *
   * @return if true the object is new.
   */
  boolean isNew();
}
