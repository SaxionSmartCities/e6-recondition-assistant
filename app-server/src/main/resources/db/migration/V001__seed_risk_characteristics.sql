-- Candidate defaults require safety review before operational use.
-- Codes are stable identifiers; do not reuse them for different meanings.
INSERT INTO risk_characteristic (id, code, characteristic, potential_hazard, example)
VALUES
  (nextval('risk_characteristic_id_seq'), 'BATTERY_PRESENT', 'Battery present', 'Fire, burns or exposure to hazardous substances if a battery is damaged or overheats.', 'Cordless vacuum cleaners and laptops.'),
  (nextval('risk_characteristic_id_seq'), 'HEATING_ELEMENT', 'Heating element present', 'Burns or fire from a hot or faulty heating element.', 'Kettles and toasters.'),
  (nextval('risk_characteristic_id_seq'), 'MAINS_VOLTAGE_EXPOSURE', 'Mains voltage exposure', 'Electric shock or fire from exposed or damaged electrical parts.', 'Washing machines and mains-powered vacuum cleaners.'),
  (nextval('risk_characteristic_id_seq'), 'STORED_CAPACITOR_ENERGY', 'Capacitors with stored energy', 'Electric shock from stored charge even after disconnection.', 'Microwave ovens and motor-driven appliances.'),
  (nextval('risk_characteristic_id_seq'), 'SHARP_PARTS', 'Sharp parts', 'Cuts or puncture injuries during handling.', 'Blender blades and food processor discs.'),
  (nextval('risk_characteristic_id_seq'), 'HOT_PARTS', 'Hot parts', 'Burns from surfaces or components that remain hot.', 'Irons and oven surfaces.'),
  (nextval('risk_characteristic_id_seq'), 'FAST_MOVING_PARTS', 'Fast-moving parts', 'Entanglement, impact or pinch injuries during operation.', 'Washing machine drums and blender blades.'),
  (nextval('risk_characteristic_id_seq'), 'PRESSURIZED_SYSTEM', 'Pressurized system or vessel', 'Sudden release of pressure or steam.', 'Pressure cookers and espresso machines.'),
  (nextval('risk_characteristic_id_seq'), 'PRESSURIZED_WATER', 'Pressurized water supply connections', 'Leaks or sudden release of water under pressure.', 'Washing machine and dishwasher supply hoses and connections.'),
  (nextval('risk_characteristic_id_seq'), 'REFRIGERANT_CIRCUIT', 'Refrigerant circuit', 'Potentially flammable refrigerant or pressurized gas.', 'Refrigerators and air conditioners.'),
  (nextval('risk_characteristic_id_seq'), 'GAS_FUEL_CONNECTION', 'Gas or combustible fuel connection', 'Leakage, fire or explosion.', 'Gas cookers and heaters.'),
  (nextval('risk_characteristic_id_seq'), 'LIQUID_RESERVOIR_RESIDUAL', 'Water or liquid reservoir or residual liquid', 'Scalding or electrical exposure if liquid leaks; residual liquid pumped out on startup can spill onto the floor, causing a slipping hazard or electrical exposure, even without a connected water supply.', 'Kettles, coffee machines, irons, washing machines and dishwashers.'),
  (nextval('risk_characteristic_id_seq'), 'HAZARDOUS_CONTAMINATION', 'Hazardous substances or contamination', 'Exposure during handling.', 'Mercury-containing lamps, residual detergent, contaminated water, mould or biological waste.'),
  (nextval('risk_characteristic_id_seq'), 'RADIATION_SOURCE', 'Radiation source', 'Exposure if safety shielding or interlocks fail.', 'Microwave ovens, UV sanitizers and laser devices.'),
  (nextval('risk_characteristic_id_seq'), 'HEAVY_UNSTABLE_EQUIPMENT', 'Heavy or unstable equipment', 'Lifting, crushing or tipping injuries.', 'Washing machines, large displays and unsecured dishwashers with open doors.'),
  (nextval('risk_characteristic_id_seq'), 'TENSIONED_MECHANISM', 'Springs or tensioned mechanisms', 'Sudden release or pinch injuries.', 'Retractable cords and appliance doors.'),
  (nextval('risk_characteristic_id_seq'), 'AUTOMATIC_REMOTE_START', 'Automatic or remote start', 'Unexpected operation.', 'Smart appliances and thermostatically controlled devices.'),
  (nextval('risk_characteristic_id_seq'), 'HIGH_NOISE_VIBRATION', 'High noise or vibration', 'Hearing or stability hazards during testing, including violent movement.', 'Blenders, power tools and washing machines during an unbalanced spin.');