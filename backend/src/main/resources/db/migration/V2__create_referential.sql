-- Reference data needed to open a ticket (I1-05): support groups and a two-level category tree.
-- Functional spec §5.2 (groups) and §8.6 (categories). Administration arrives in I3: until then
-- only migrations write these tables. Never deleted once used, only deactivated (RG-17).

CREATE TABLE SUPPORT_GROUP (
    ID            NUMBER GENERATED ALWAYS AS IDENTITY,
    CODE          VARCHAR2(40 CHAR)  NOT NULL,
    LABEL         VARCHAR2(100 CHAR) NOT NULL,
    SUPPORT_LEVEL VARCHAR2(2 CHAR)   NOT NULL,
    ACTIVE        BOOLEAN DEFAULT TRUE NOT NULL,
    CONSTRAINT PK_SUPPORT_GROUP PRIMARY KEY (ID),
    CONSTRAINT UK_SUPPORT_GROUP_CODE UNIQUE (CODE),
    CONSTRAINT CK_SUPPORT_GROUP_CODE CHECK (REGEXP_LIKE(CODE, '^[A-Z][A-Z0-9_]*$')),
    CONSTRAINT CK_SUPPORT_GROUP_LEVEL CHECK (SUPPORT_LEVEL IN ('N1', 'N2'))
);

-- Two levels: a root category (no parent) and its subcategories. The depth itself cannot be
-- checked by a constraint (it would read another row): the domain enforces it in I3.
CREATE TABLE CATEGORY (
    ID               NUMBER GENERATED ALWAYS AS IDENTITY,
    CODE             VARCHAR2(40 CHAR)  NOT NULL,
    LABEL            VARCHAR2(100 CHAR) NOT NULL,
    PARENT_ID        NUMBER,
    -- Required on a root; on a subcategory, NULL means "the group of its root".
    DEFAULT_GROUP_ID NUMBER,
    ACTIVE           BOOLEAN DEFAULT TRUE NOT NULL,
    CONSTRAINT PK_CATEGORY PRIMARY KEY (ID),
    CONSTRAINT UK_CATEGORY_CODE UNIQUE (CODE),
    CONSTRAINT CK_CATEGORY_CODE CHECK (REGEXP_LIKE(CODE, '^[A-Z][A-Z0-9_]*$')),
    CONSTRAINT CK_CATEGORY_ROOT_HAS_GROUP CHECK (PARENT_ID IS NOT NULL OR DEFAULT_GROUP_ID IS NOT NULL),
    CONSTRAINT CK_CATEGORY_NOT_OWN_PARENT CHECK (PARENT_ID <> ID),
    CONSTRAINT FK_CATEGORY_PARENT FOREIGN KEY (PARENT_ID) REFERENCES CATEGORY (ID),
    CONSTRAINT FK_CATEGORY_DEFAULT_GROUP FOREIGN KEY (DEFAULT_GROUP_ID) REFERENCES SUPPORT_GROUP (ID)
);

-- Oracle does not index foreign keys: without these, changing a parent row locks the whole
-- child table.
CREATE INDEX IX_CATEGORY_PARENT ON CATEGORY (PARENT_ID);
CREATE INDEX IX_CATEGORY_DEFAULT_GROUP ON CATEGORY (DEFAULT_GROUP_ID);

INSERT INTO SUPPORT_GROUP (CODE, LABEL, SUPPORT_LEVEL) VALUES
    ('WORKSTATION',     'Poste de travail',    'N1'),
    ('ACCOUNTS_ACCESS', 'Comptes et accès',    'N1'),
    ('NETWORK_TELECOM', 'Réseau et télécom',   'N2'),
    ('BUSINESS_APPS',   'Applications métier', 'N2');

-- Identifiers are generated: rows refer to each other by their stable code.
INSERT INTO CATEGORY (CODE, LABEL, DEFAULT_GROUP_ID)
SELECT root.CODE, root.LABEL, grp.ID
FROM (VALUES
        ('HARDWARE',      'Matériel',            'WORKSTATION'),
        ('SOFTWARE',      'Logiciel',            'WORKSTATION'),
        ('ACCOUNTS',      'Comptes et accès',    'ACCOUNTS_ACCESS'),
        ('NETWORK',       'Réseau',              'NETWORK_TELECOM'),
        ('BUSINESS_APPS', 'Applications métier', 'BUSINESS_APPS')
     ) root (CODE, LABEL, GROUP_CODE)
JOIN SUPPORT_GROUP grp ON grp.CODE = root.GROUP_CODE;

INSERT INTO CATEGORY (CODE, LABEL, PARENT_ID)
SELECT sub.CODE, sub.LABEL, parent.ID
FROM (VALUES
        ('HW_WORKSTATION',         'Poste de travail',         'HARDWARE'),
        ('HW_DISPLAY_PERIPHERALS', 'Écran et périphériques',   'HARDWARE'),
        ('HW_PRINTER',             'Imprimante',               'HARDWARE'),
        ('HW_MOBILE_PHONE',        'Téléphone mobile',         'HARDWARE'),
        ('SW_OFFICE',              'Bureautique',              'SOFTWARE'),
        ('SW_EMAIL',               'Messagerie',               'SOFTWARE'),
        ('SW_INSTALLATION',        'Installation de logiciel', 'SOFTWARE'),
        ('ACC_PASSWORD',           'Mot de passe',             'ACCOUNTS'),
        ('ACC_CREATION',           'Création de compte',       'ACCOUNTS'),
        ('ACC_APP_RIGHTS',         'Droits applicatifs',       'ACCOUNTS'),
        ('NET_WIFI',               'Wi-Fi',                    'NETWORK'),
        ('NET_VPN',                'VPN',                      'NETWORK'),
        ('NET_SITE_CONNECTIVITY',  'Connectivité du site',     'NETWORK'),
        ('NET_LANDLINE',           'Téléphonie fixe',          'NETWORK'),
        ('APP_ERP',                'ERP',                      'BUSINESS_APPS'),
        ('APP_PRODUCTION',         'Logiciel de production',   'BUSINESS_APPS'),
        ('APP_HR_TOOLS',           'Outils RH',                'BUSINESS_APPS')
     ) sub (CODE, LABEL, PARENT_CODE)
JOIN CATEGORY parent ON parent.CODE = sub.PARENT_CODE;

-- Read only for the application until the administration (I3); never DELETE (RG-17).
GRANT SELECT ON SUPPORT_GROUP TO ITSM_APP_ROLE;
GRANT SELECT ON CATEGORY TO ITSM_APP_ROLE;
