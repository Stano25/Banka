-- Iba pre prázdnu školskú databázu. Prihlasovacie údaje sú v dokumentácii.
INSERT INTO klienti (meno, priezvisko, email, heslo, pristupove_prava) VALUES
    ('Admin', 'Bankár', 'operator@banka.sk', 'pbkdf2:sha256:1000000$3EH24EG8tqxa820v$5fb0be4d2ad1bbbe645430c5f2bc2c0fc197ccfc5eb812fb118f69be6c187183', 'operator'),
    ('Eva', 'Malá', 'eva.mala@test.sk', 'pbkdf2:sha256:1000000$5gWayEPKaLeZX3Gi$35e1125119b7c6a94fc3ee63d45235c4e8c1ff363ee3674906ab0349177508da', 'majitel'),
    ('Ján', 'Novák', 'jan.novak@test.sk', 'pbkdf2:sha256:1000000$Zq43M51w68p0ttCI$a985f0be2410cc1d89022d289e63d1bfef411684ca9711906649e34a3f6d2fe7', 'majitel');

-- ID môže byť vyššie ako 1 aj v prázdnej tabuľke s AUTOINCREMENT.
INSERT INTO profily (id_klienta, datum_narodenia, adresa, telefon)
    SELECT id, '1998-06-14', 'Hlavná 12, Žilina', '+421 900 111 222'
    FROM klienti WHERE email = 'eva.mala@test.sk';
INSERT INTO profily (id_klienta, datum_narodenia, adresa, telefon)
    SELECT id, '1989-10-25', 'Lesná 5, Martin', '+421 900 333 444'
    FROM klienti WHERE email = 'jan.novak@test.sk';

INSERT INTO ucty (cislo_uctu, id_majitela, typ_uctu, zostatok, urok, limit_precerpania, urok_v_minuse)
    SELECT 'SK30000000000003', id, 'BEZNY', 1250, 1, 0, 0
    FROM klienti WHERE email = 'eva.mala@test.sk';
INSERT INTO ucty (cislo_uctu, id_majitela, typ_uctu, zostatok, urok, limit_precerpania, urok_v_minuse)
    SELECT 'SK10000000000002', id, 'MINUS', 380, 1, 200, 12
    FROM klienti WHERE email = 'jan.novak@test.sk';
