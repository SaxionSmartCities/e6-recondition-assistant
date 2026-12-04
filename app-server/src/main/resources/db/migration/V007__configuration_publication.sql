CREATE TABLE configuration_publication_gate (id integer PRIMARY KEY CHECK (id = 1));
INSERT INTO configuration_publication_gate (id) VALUES (1);

CREATE UNIQUE INDEX configuration_one_published_per_set
    ON configuration_version (configuration_set_id) WHERE status = 'PUBLISHED';