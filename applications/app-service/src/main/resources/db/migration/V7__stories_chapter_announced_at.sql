-- announced_at: cuando se aviso en Discord que el capitulo salio. NULL = aun no se anuncio.
-- Un job busca los capitulos con publish_at <= now() y announced_at NULL, los anuncia y los marca.
ALTER TABLE stories.chapter ADD COLUMN announced_at TIMESTAMPTZ;

-- Lo ya publicado al aplicar esta migracion cuenta como anunciado: si no, el primer arranque anunciaria todo el
-- catalogo de golpe. Los programados (fecha futura) quedan pendientes y se anuncian cuando llegue su hora.
UPDATE stories.chapter SET announced_at = publish_at WHERE publish_at IS NOT NULL AND publish_at <= now();

-- Solo los pendientes: el job consulta este indice cada minuto.
CREATE INDEX chapter_unannounced_idx ON stories.chapter (publish_at) WHERE announced_at IS NULL;
