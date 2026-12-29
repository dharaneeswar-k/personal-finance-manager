"""Where the database is changes how the backend starts. Only made-up addresses here."""

import importlib.util
import pathlib

import pytest

spec = importlib.util.spec_from_file_location("start", pathlib.Path(__file__).parents[1] / "render" / "start.py")
start = importlib.util.module_from_spec(spec)
spec.loader.exec_module(start)


def test_the_address_from_neon_becomes_the_one_java_wants():
    got = start.database(" 'postgresql://me:p%40ss%2Fword@ep-cool-sun-a1-pooler.ap-southeast-1.aws.neon.tech/neondb?sslmode=require&channel_binding=require' ")
    assert got == {
        "DB_URL": "jdbc:postgresql://ep-cool-sun-a1.ap-southeast-1.aws.neon.tech:5432/neondb?sslmode=require&channelBinding=require",
        "DB_USER": "me",
        "DB_PASSWORD": "p@ss/word",
    }


def test_the_database_next_to_the_app_is_asked_as_it_is():
    got = start.database("postgresql://me:word@dpg-abc-a/money")
    assert got["DB_URL"] == "jdbc:postgresql://dpg-abc-a:5432/money"
    assert start.around(got) == {}  # it has no meter, and its end date is the one from Render


def test_a_database_on_the_internet_is_always_encrypted_and_may_sleep():
    got = start.database("postgres://me:word@db.example.com:6000/money")
    assert got["DB_URL"] == "jdbc:postgresql://db.example.com:6000/money?sslmode=require"
    around = start.around(got)
    assert around["SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE"] == "0"
    assert around["DATABASE_ENDS_ON"] == ""


@pytest.mark.parametrize("wrong", ["", "neon.tech/db", "https://me:word@host.x/db", "postgresql://host.x/db", "postgresql://me:word@host.x"])
def test_a_wrong_address_stops_with_words_and_never_shows_it(wrong):
    with pytest.raises(SystemExit) as stop:
        start.database(wrong)
    assert "DATABASE_URL is not right" in str(stop.value)
    assert "word" not in str(stop.value).replace("password", "")
