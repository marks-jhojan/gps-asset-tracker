CREATE TABLE devices (
	device_id VARCHAR NOT NULL, 
	device_model VARCHAR NOT NULL, 
	android_version VARCHAR NOT NULL, 
	first_seen BIGINT, 
	last_seen BIGINT, 
	last_latitude FLOAT, 
	last_longitude FLOAT, 
	battery_level INTEGER, 
	is_charging BOOLEAN, 
	network_type VARCHAR, last_status_event VARCHAR DEFAULT 'TRACKING_ACTIVE', last_status_message VARCHAR DEFAULT 'Seguimiento Activo', last_location_timestamp BIGINT, last_status_timestamp BIGINT, gps_enabled BOOLEAN, tracking_enabled BOOLEAN, 
	PRIMARY KEY (device_id)
);
CREATE TABLE location_records (
	id INTEGER NOT NULL, 
	uuid VARCHAR NOT NULL, 
	device_id VARCHAR NOT NULL, 
	latitude FLOAT NOT NULL, 
	longitude FLOAT NOT NULL, 
	accuracy FLOAT NOT NULL, 
	speed FLOAT NOT NULL, 
	bearing FLOAT NOT NULL, 
	altitude FLOAT NOT NULL, 
	battery_level INTEGER NOT NULL, 
	is_charging BOOLEAN, 
	network_type VARCHAR NOT NULL, 
	provider VARCHAR NOT NULL, 
	timestamp BIGINT NOT NULL, 
	created_at BIGINT, 
	PRIMARY KEY (id), 
	FOREIGN KEY(device_id) REFERENCES devices (device_id)
);