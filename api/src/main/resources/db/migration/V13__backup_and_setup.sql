-- The password that the host's settings had last time. While that one stays the same, a password he changes in the app stays too.
alter table app_user add column host_password_hash text;

-- What locks his backups, made from his password. The nightly backup needs it, because nobody types a password at night.
create table backup_lock (
  id int primary key default 1 check (id = 1),
  salt bytea not null,
  rounds int not null,
  secret bytea not null
);

-- The nightly script's own key. It can only fetch a locked backup. Only its hash is kept.
create table backup_token (
  id int primary key default 1 check (id = 1),
  token_hash text not null,
  created_at timestamptz not null
);

-- SERVER: infra/backup.sh. HAND: he saved the file himself. NIGHTLY: the script put it into his Google Drive.
alter table backup_log add column kind text not null default 'SERVER' check (kind in ('SERVER', 'HAND', 'NIGHTLY'));

-- The steps of the first setup that he does not want.
create table setup_skip (step text primary key);
