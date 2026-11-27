create table risk_characteristic_device_type (
  device_type_id bigint not null,
  risk_characteristic_id bigint not null,
  override_action varchar(7) not null check (override_action in ('INCLUDE', 'EXCLUDE')),
  primary key (device_type_id, risk_characteristic_id),
  foreign key (device_type_id) references device_type (id),
  foreign key (risk_characteristic_id) references risk_characteristic (id)
);