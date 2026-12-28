-- The daily price of every gold fund. His own gold price moves as much as they do.
create table gold_fund (
  code text not null,
  nav_date date not null,
  nav numeric(18,4) not null check (nav > 0),
  primary key (code, nav_date)
);

-- What is known today, so the first change shows after the next market day. Same words as in GoldPrices.
insert into gold_fund (code, nav_date, nav) select code, nav_date, nav from fund_scheme
  where name ~* 'gold' and name ~* '(\metf\M|exchange traded)' and name !~* '(silver|fund of fund|\mfof\M|idcw|dividend)' and nav > 0;

-- AMFI added two columns, Plan and Option, and they ended up inside the names: "Some Fund;Direct Plan;Growth" or "Some Fund;;".
update fund_scheme set name = regexp_replace(regexp_replace(name, '[;[:space:]]+$', ''), '[[:space:]]*;[;[:space:]]*', ' - ', 'g') where name like '%;%';
update investment set name = regexp_replace(regexp_replace(name, '[;[:space:]]+$', ''), '[[:space:]]*;[;[:space:]]*', ' - ', 'g') where type = 'FUND' and name like '%;%';
