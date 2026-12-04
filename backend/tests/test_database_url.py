# I want to paste the MySQL address exactly as my host (Aiven) shows it, so these
# tests check that the app turns it into something SQLAlchemy and mysql-connector accept.
from core.database import sqlalchemy_database_url


def test_TC29_mysql_address_gets_the_driver_and_loses_ssl_mode():
    pasted = "mysql://avnadmin:abc123@fittmm-db.aivencloud.com:12345/defaultdb?ssl-mode=REQUIRED"
    expected = "mysql+mysqlconnector://avnadmin:abc123@fittmm-db.aivencloud.com:12345/defaultdb"
    assert sqlalchemy_database_url(pasted) == expected


def test_TC30_other_addresses_and_options_are_left_alone():
    # An address that already names the driver shouldn't change
    ready = "mysql+mysqlconnector://fitness_user:pw@localhost/fitness_app"
    assert sqlalchemy_database_url(ready) == ready
    # Since only ssl-mode is a problem, I keep any other option
    assert (
        sqlalchemy_database_url("mysql://u:p@h:1/db?ssl-mode=REQUIRED&charset=utf8mb4")
        == "mysql+mysqlconnector://u:p@h:1/db?charset=utf8mb4"
    )
    # The tests use SQLite, which I don't touch
    assert sqlalchemy_database_url("sqlite:///./test.db") == "sqlite:///./test.db"
    assert sqlalchemy_database_url(None) is None
