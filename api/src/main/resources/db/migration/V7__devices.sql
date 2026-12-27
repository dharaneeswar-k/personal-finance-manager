-- Logins live in the database, so a restart does not log him out and he can end one from another device.
-- The first four tables have the names and columns that Spring Session and Spring Security expect.
create table spring_session (
    primary_id char(36) not null primary key,
    session_id char(36) not null unique,
    creation_time bigint not null,
    last_access_time bigint not null,
    max_inactive_interval int not null,
    expiry_time bigint not null,
    principal_name varchar(100)
);
create index on spring_session (expiry_time);
create index on spring_session (principal_name);
create table spring_session_attributes (
    session_primary_id char(36) not null references spring_session on delete cascade,
    attribute_name varchar(200) not null,
    attribute_bytes bytea not null,
    primary key (session_primary_id, attribute_name)
);

create table user_entities (
    id varchar(1000) not null primary key,
    name varchar(100) not null,
    display_name varchar(200)
);
create table user_credentials (
    credential_id varchar(1000) not null primary key,
    user_entity_user_id varchar(1000) not null,
    public_key bytea not null,
    signature_count bigint,
    uv_initialized boolean,
    backup_eligible boolean not null,
    authenticator_transports varchar(1000),
    public_key_credential_type varchar(100),
    backup_state boolean not null,
    attestation_object bytea,
    attestation_client_data_json bytea,
    created timestamp,
    last_used timestamp,
    label varchar(1000) not null
);

-- One key pair for this server, made the first time he turns notifications on.
create table push_key (
    id int primary key default 1 check (id = 1),
    public_key bytea not null,
    private_key bytea not null
);
create table push_device (
    id bigint generated always as identity primary key,
    endpoint text not null unique,
    p256dh bytea not null,
    auth bytea not null,
    created_at timestamptz not null
);
alter table notice add column pushed boolean not null default false;

-- Written by infra/backup.sh, shown in Settings.
create table backup_log (
    id bigint generated always as identity primary key,
    made_at timestamptz not null default now(),
    size_bytes bigint not null,
    off_site boolean not null
);
