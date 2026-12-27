-- What he owned minus what he owed, once a day, for the line in Reports.
create table net_worth (
  day date primary key,
  amount bigint not null
);
