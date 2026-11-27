create sequence risk_characteristic_id_seq start with 1 increment by 1;

create table risk_characteristic (
  id bigint not null primary key,
  code varchar(32) not null unique,
  characteristic varchar(255) not null,
  potential_hazard varchar(255),
  example varchar(255)
);