package nl.saxion.e6.recondition.repository;

import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceUnitUtil;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;
import nl.saxion.e6.recondition.filter.SortDirection;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.utils.PagedResult;
import org.hibernate.graph.GraphSemantic;
import org.hibernate.query.criteria.JpaCriteriaQuery;
import org.hibernate.query.criteria.JpaPath;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

public abstract class AbstractDao<T, ID> {

  protected abstract EntityManager getEntityManager();

  private final Class<T> persistentClass;
  private final Class<ID> primaryKeyClass;

  @SuppressWarnings("unchecked")
  protected AbstractDao(Class<T> entityClass) {
    this((Class<ID>) Long.class, entityClass);
  }

  protected AbstractDao(Class<ID> pkClass, Class<T> entityClass) {
    this.primaryKeyClass = pkClass;
    this.persistentClass = entityClass;
  }

  public Class<ID> getPrimaryKeyClass() {
    return primaryKeyClass;
  }

  public Class<T> getPersistentClass() {
    return this.persistentClass;
  }

  public T getReference(ID id) {
    return getEntityManager().getReference(getPersistentClass(), id);
  }

  public void clear() {
    getEntityManager().clear();
  }

  public void flush() {
    getEntityManager().flush();
  }

  public boolean contains(T entity) {
    return getEntityManager().contains(entity);
  }

  public void detach(T entity) {
    getEntityManager().detach(entity);
  }

  /**
   * Find by primary key. Search for an entity of the specified class and primary key. If the entity
   * instance is contained in the persistence context, it is returned from there.
   *
   * @param id the id of the object to lookup
   * @return the found entity instance or null if the entity does not exist, as an Optional.
   * @throws IllegalArgumentException if the first argument does not denote an entity type or the
   *     second argument is is not a valid type for that entity's primary key or is null
   */
  public Optional<T> find(ID id) {
    return Optional.ofNullable(getEntityManager().find(getPersistentClass(), id));
  }

  /**
   * Find by primary key, using the specified properties. Search for an entity of the specified
   * class and primary key. If the entity instance is contained in the persistence context, it is
   * returned from there. If a vendor-specific property or hint is not recognized, it is silently
   * ignored.
   *
   * @param id the id of the object to lookup
   * @param properties standard and vendor-specific properties and hints
   * @return the found entity instance or null if the entity does not exist, as an Optional.
   * @throws IllegalArgumentException if the first argument does not denote an entity type or the
   *     second argument is is not a valid type for that entity's primary key or is null
   * @since Java Persistence 2.0
   */
  public Optional<T> find(ID id, Map<String, Object> properties) {
    return Optional.ofNullable(getEntityManager().find(getPersistentClass(), id, properties));
  }

  public void refresh(T entity) {
    getEntityManager().refresh(entity);
  }

  public T save(T entity) {
    getEntityManager().persist(entity);
    return entity;
  }

  public T merge(T entity) {
    return getEntityManager().merge(entity);
  }

  public void remove(T entity) {
    getEntityManager().remove(entity);
  }

  public List<T> findAll() {
    CriteriaBuilder cb = getEntityManager().getCriteriaBuilder();
    CriteriaQuery<T> cq = cb.createQuery(getPersistentClass());
    Root<T> rootEntry = cq.from(getPersistentClass());
    CriteriaQuery<T> all = cq.select(rootEntry);
    TypedQuery<T> allQuery = getEntityManager().createQuery(all);
    return allQuery.getResultList();
  }

  public PagedResult<ID> findAll(Integer maxResults, Integer offset) {
    CriteriaBuilder cb = getEntityManager().getCriteriaBuilder();
    Long totalCount = null;
    List<ID> results = Collections.emptyList();
    if (maxResults == 0) {
      CriteriaQuery<Long> cqc = cb.createQuery(Long.class);
      Root<T> root = cqc.from(getPersistentClass());
      cqc.select(cb.count(root));
      totalCount = getEntityManager().createQuery(cqc).getSingleResult();
    } else {
      CriteriaQuery<ID> cq = cb.createQuery(getPrimaryKeyClass());
      Root<T> rootEntry = cq.from(getPersistentClass());
      cq.select(rootEntry.get(rootEntry.getModel().getDeclaredId(getPrimaryKeyClass())));
      TypedQuery<ID> tq = getEntityManager().createQuery(cq);
      tq.setFirstResult(offset);
      tq.setMaxResults(maxResults);
      results = tq.getResultList();
    }
    return new PagedResult<>(results, maxResults, offset, totalCount);
  }

  /**
   * Given a list of identifiers, return the objects according the graph and the query hint type.
   * The output list has NOT necessarily the same order as the input list, specify a keyMapper to
   * guarantee the same order.
   *
   * @param ids A list of primary keys
   * @param graphName The name of the named entity graph to apply.
   * @param queryHintType the JPA query hint name: jakarta.persistence.fetchgraph or
   *     jakarta.persistence.loadgraph
   * @param keyMapper a keymapper function, mapping the domain object to the identity key.
   * @return a list of objects.
   */
  protected List<T> queryGraphs(
      List<ID> ids, String graphName, String queryHintType, Function<T, ID> keyMapper) {
    if (ids == null || ids.isEmpty()) {
      return Collections.emptyList();
    }
    CriteriaBuilder cb = getEntityManager().getCriteriaBuilder();
    CriteriaQuery<T> cq = cb.createQuery(getPersistentClass());
    Root<T> rootEntry = cq.from(getPersistentClass());
    cq.select(rootEntry);
    Expression<ID> exp = rootEntry.get(rootEntry.getModel().getDeclaredId(getPrimaryKeyClass()));
    cq.where(exp.in(ids));
    TypedQuery<T> tq = getEntityManager().createQuery(cq);
    if (graphName != null) {
      tq.setHint(queryHintType, getEntityManager().getEntityGraph(graphName));
    }
    List<T> results = tq.getResultList();
    if (keyMapper != null) {
      Map<ID, T> resultMap =
          results.stream().collect(Collectors.toMap(keyMapper, Function.identity()));
      // Now return the rows in the same order as the ids.
      results = ids.stream().map(resultMap::get).collect(Collectors.toList());
    }
    return results;
  }

  /**
   * Uses the Hibernate createCountQuery to perform the normal query plus a count query in one call.
   *
   * @param cq Hibernate criteria query.
   * @param path Hibernate path of the identifier.
   * @param sortDir The sorting direction of the identifier
   * @param cursor The cursor
   * @return A PagedResult object with the total count as well as a result list.
   */
  public PagedResult<ID> queryIdList(
      JpaCriteriaQuery<ID> cq, JpaPath<ID> path, SortDirection sortDir, Cursor cursor) {
    var cb = getEntityManager().getCriteriaBuilder();
    Long totalCount = getEntityManager().createQuery(cq.createCountQuery()).getSingleResult();
    var results = Collections.<ID>emptyList();
    if (!cursor.isCountingQuery()) {
      cq.select(path);
      if (cq.getOrderList() == null || cq.getOrderList().isEmpty()) {
        cq.orderBy((sortDir == SortDirection.ASC) ? cb.asc(path) : cb.desc(path));
      }
      var tq = getEntityManager().createQuery(cq);
      tq.setFirstResult(cursor.getOffset());
      tq.setMaxResults(cursor.getMaxResults());
      results = tq.getResultList();
    }
    return new PagedResult<>(results, cursor, totalCount);
  }

  public List<T> loadGraphs(List<ID> ids, String graphName, Function<T, ID> keyMapper) {
    return queryGraphs(ids, graphName, GraphSemantic.LOAD.getJakartaHintName(), keyMapper);
  }

  public List<T> fetchGraphs(List<ID> ids, String graphName, Function<T, ID> keyMapper) {
    return queryGraphs(ids, graphName, GraphSemantic.FETCH.getJakartaHintName(), keyMapper);
  }

  public boolean isLoaded(T entity) {
    PersistenceUnitUtil puu = getEntityManager().getEntityManagerFactory().getPersistenceUnitUtil();
    return puu.isLoaded(entity);
  }

  public boolean isLoaded(T entity, String attributeName) {
    PersistenceUnitUtil puu = getEntityManager().getEntityManagerFactory().getPersistenceUnitUtil();
    return puu.isLoaded(entity, attributeName);
  }

  public Map<String, Object> createLoadHint(String graphName) {
    Object entityGraph = null;
    if (graphName != null) {
      entityGraph = getEntityManager().getEntityGraph(graphName);
    }
    return entityGraph != null
        ? Collections.singletonMap(GraphSemantic.LOAD.getJakartaHintName(), entityGraph)
        : Collections.emptyMap();
  }

  public Map<String, Object> createFetchHint(String graphName) {
    Object entityGraph = null;
    if (graphName != null) {
      entityGraph = getEntityManager().getEntityGraph(graphName);
    }
    return entityGraph != null
        ? Collections.singletonMap(GraphSemantic.FETCH.getJakartaHintName(), entityGraph)
        : Collections.emptyMap();
  }

  public Optional<T> loadGraph(ID id, String graphName) {
    return Optional.ofNullable(
        id == null
            ? null
            : getEntityManager().find(getPersistentClass(), id, createLoadHint(graphName)));
  }

  public Optional<T> fetchGraph(ID id, String graphName) {
    return Optional.ofNullable(
        id == null
            ? null
            : getEntityManager().find(getPersistentClass(), id, createFetchHint(graphName)));
  }

  public EntityGraph<?> getEntityGraph(String graphName) {
    return getEntityManager().getEntityGraph(graphName);
  }

  protected interface ObjectPersistenceStrategy<T> {
    /**
     * Return the primary key of the entity.
     *
     * @param obj The entity
     * @return The primary key.
     */
    public Object getKey(T obj);

    /**
     * Prepares the object to merge for merging, i.e., set parent identifiers etc.
     *
     * @param soll the input to save.
     * @param ist the current value in the database.
     */
    void preMerge(T soll, T ist);
  }

  /**
   * Saves the set of <code>soll</code> objects to the database, using CRUD statements. Objects only
   * in <code>ist</code> are removed. Objects only in <code>soll</code> are created. Objects in both
   * collections are merged.
   *
   * @param soll The new set to save (not in persistence context)
   * @param ist The old set in the database (in persistence context)
   * @param strategy The strategy to use.
   * @return The list of soll objects in the persistence context.
   */
  protected Collection<T> persistObjects(
      Collection<T> soll, Collection<T> ist, ObjectPersistenceStrategy<T> strategy) {
    // Index the input list (soll)
    Map<Object, T> sollmap = new HashMap<Object, T>();
    for (T so : soll) {
      sollmap.put(strategy.getKey(so), so);
    }
    // Index the database list (ist), check at the same time presence in the input list
    Map<Object, T> istmap = new HashMap<Object, T>();
    for (T io : ist) {
      Object key = strategy.getKey(io);
      if (sollmap.containsKey(key)) {
        istmap.put(key, io);
      } else {
        // Not in the new list, so remove it from the database
        remove(io);
      }
    }
    // Now we have only objects that must be inserted or updated
    List<T> so_db = new ArrayList<T>();
    for (T so : soll) {
      // Set the resolved object
      T io = istmap.get(strategy.getKey(so));
      // io can be null if so is a new object
      strategy.preMerge(so, io);
      T obj_db = null;
      if (io != null) {
        obj_db = merge(so);
      } else {
        obj_db = save(so);
      }
      so_db.add(obj_db);
    }
    return so_db;
  }
}
