"""Pripraví spoločnú SQLite databázu aj bez spustenia webu."""

from db import priprav_databazu

if __name__ == "__main__":
    priprav_databazu()
    print("Databáza banky je pripravená.")
