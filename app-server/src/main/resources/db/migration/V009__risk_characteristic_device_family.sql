create table risk_characteristic_device_family (
  device_family_id bigint not null,
  risk_characteristic_id bigint not null,
  primary key (device_family_id, risk_characteristic_id),
  foreign key (device_family_id) references device_family (id),
  foreign key (risk_characteristic_id) references risk_characteristic (id)
);