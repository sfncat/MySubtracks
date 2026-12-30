import { common } from '@kit.AbilityKit';
import { preferences, relationalStore } from '@kit.ArkData';
import { fileIo } from '@kit.CoreFileKit';
import { util } from '@kit.ArkTS';
import { http } from '@kit.NetworkKit';
import { window } from '@kit.ArkUI';
import { BusinessError } from '@kit.BasicServicesKit';
import { hilog } from '@kit.PerformanceAnalysisKit';
import { OhosPlayerBridge, OhosPlayerEventSink } from './OhosPlayerBridge';

const DOMAIN: number = 0x5342;
const TAG: string = 'SubtracksPlatformBridge';
const DB_NAME: string = 'subtracks.db';
const PREFS_NAME: string = 'subtracks_prefs';
const MAX_HTTP_BODY_BYTES: number = 50 * 1024 * 1024;

type SqlArg = number | string | boolean | null;

interface SqlStatement {
  sql: string;
  args?: Array<SqlArg>;
}

interface ColumnSpec {
  name: string;
  type: 'text' | 'int' | 'real' | 'bool';
}

/** Shape mirrors Kotlin @KNExportInterface OhosHttpSink. */
export interface OhosHttpSink {
  onResponse(statusCode: number, body: string | null, error: string | null): void;
}

/** Shape mirrors Kotlin @KNExportInterface OhosBinarySink (base64 of ArrayBuffer). */
export interface OhosBinarySink {
  onResponse(statusCode: number, bodyBase64: string | null, error: string | null): void;
}

/** Shape mirrors Kotlin @KNExportInterface OhosSqliteSink. */
export interface OhosSqliteSink {
  onResult(rowsJson: string | null, error: string | null): void;
}

/** Shape mirrors Kotlin @KNExportInterface OhosPrefsSink. */
export interface OhosPrefsSink {
  onResult(entriesJson: string | null, error: string | null): void;
}

/** Shape mirrors Kotlin @KNExportInterface OhosFileSink. */
export interface OhosFileSink {
  onResult(path: string | null, error: string | null): void;
}

/**
 * ArkTS implementation of Kotlin's OhosPlatformServices. Every method MUST invoke its sink
 * exactly once (even on failure) so the suspended Kotlin coroutine is always resumed.
 */
export class OhosPlatformBridgeImpl {
  private readonly context: common.UIAbilityContext;
  private readonly player: OhosPlayerBridge;
  private db: relationalStore.RdbStore | undefined = undefined;
  private initPromise: Promise<void> | undefined = undefined;
  private prefs: preferences.Preferences | undefined = undefined;
  private prefsInitPromise: Promise<void> | undefined = undefined;

  constructor(context: common.UIAbilityContext) {
    this.context = context;
    this.player = new OhosPlayerBridge(context);
  }

  /** @ohos.net.http. Each request creates its own HttpRequest and destroys it on completion. */
  httpGet(url: string, timeoutMs: number, sink: OhosHttpSink): void {
    const request = http.createHttp();
    const options: http.HttpRequestOptions = {
      method: http.RequestMethod.GET,
      header: { 'Accept': 'application/xml' },
      connectTimeout: timeoutMs,
      readTimeout: timeoutMs,
      expectDataType: http.HttpDataType.STRING,
      maxLimit: MAX_HTTP_BODY_BYTES,
    };
    request.request(url, options, (err: BusinessError, data: http.HttpResponse) => {
      try {
        const status = data?.responseCode ?? -1;
        const body = typeof data?.result === 'string' ? data.result : null;
        if (err && status < 0) {
          sink.onResponse(-1, null, `http code=${err.code} ${err.message}`);
        } else {
          sink.onResponse(status, body, err ? `http code=${err.code} ${err.message}` : null);
        }
      } catch (failure) {
        sink.onResponse(-1, null, `http callback: ${String(failure)}`);
      } finally {
        request.destroy();
      }
    });
  }

  /** Binary GET for cover art: expectDataType=ARRAY_BUFFER, result base64-encoded back to Kotlin. */
  httpGetBytes(url: string, timeoutMs: number, sink: OhosBinarySink): void {
    const request = http.createHttp();
    const options: http.HttpRequestOptions = {
      method: http.RequestMethod.GET,
      connectTimeout: timeoutMs,
      readTimeout: timeoutMs,
      expectDataType: http.HttpDataType.ARRAY_BUFFER,
      maxLimit: MAX_HTTP_BODY_BYTES,
    };
    request.request(url, options, (err: BusinessError, data: http.HttpResponse) => {
      try {
        const status = data?.responseCode ?? -1;
        if (err && status < 0) {
          sink.onResponse(-1, null, `http code=${err.code} ${err.message}`);
        } else if (data?.result instanceof ArrayBuffer) {
          const bytes = new Uint8Array(data.result);
          const encoded = new util.Base64Helper().encodeToStringSync(bytes);
          sink.onResponse(status, encoded, err ? `http code=${err.code} ${err.message}` : null);
        } else {
          sink.onResponse(status, null, 'http binary response is not ArrayBuffer');
        }
      } catch (failure) {
        sink.onResponse(-1, null, `http binary callback: ${String(failure)}`);
      } finally {
        request.destroy();
      }
    });
  }

  /** @ohos.data.relationalStore: executes a JSON statement batch inside one SQLite transaction. */
  sqliteExecBatch(statementsJson: string, sink: OhosSqliteSink): void {
    let statements: Array<SqlStatement> = [];
    try {
      statements = JSON.parse(statementsJson) as Array<SqlStatement>;
    } catch (failure) {
      sink.onResult(null, `invalid statements JSON: ${String(failure)}`);
      return;
    }
    this.ready()
      .then(async (db: relationalStore.RdbStore) => {
        await db.beginTransaction();
        try {
          for (const stmt of statements) {
            await db.executeSql(stmt.sql, stmt.args ?? []);
          }
          await db.commit();
          sink.onResult(null, null);
        } catch (failure) {
          await db.rollBack();
          hilog.error(DOMAIN, TAG, 'batch failed: %{public}s', String(failure));
          sink.onResult(null, String(failure));
        }
      })
      .catch((failure: BusinessError) => {
        sink.onResult(null, `db batch: ${failure.message ?? String(failure)}`);
      });
  }

  /** @ohos.data.relationalStore: typed projection serialized as a JSON array of row objects. */
  sqliteQuery(sql: string, argsJson: string, columnsJson: string, sink: OhosSqliteSink): void {
    let args: Array<SqlArg> = [];
    let columns: Array<ColumnSpec> = [];
    try {
      args = JSON.parse(argsJson) as Array<SqlArg>;
      columns = JSON.parse(columnsJson) as Array<ColumnSpec>;
    } catch (failure) {
      sink.onResult(null, `invalid query JSON: ${String(failure)}`);
      return;
    }
    this.ready()
      .then(async (db: relationalStore.RdbStore) => {
        const resultSet = await db.querySql(sql, args);
        try {
          const rows: Array<Record<string, string | number | boolean>> = [];
          while (resultSet.goToNextRow()) {
            const row: Record<string, string | number | boolean> = {};
            for (const col of columns) {
              const index = resultSet.getColumnIndex(col.name);
              if (index < 0 || resultSet.isColumnNull(index)) {
                continue;
              }
              switch (col.type) {
                case 'text':
                  row[col.name] = resultSet.getString(index);
                  break;
                case 'int':
                  row[col.name] = resultSet.getLong(index);
                  break;
                case 'real':
                  row[col.name] = resultSet.getDouble(index);
                  break;
                case 'bool':
                  row[col.name] = resultSet.getLong(index) !== 0;
                  break;
              }
            }
            rows.push(row);
          }
          sink.onResult(JSON.stringify(rows), null);
        } finally {
          resultSet.close();
        }
      })
      .catch((failure: BusinessError) => {
        hilog.error(DOMAIN, TAG, 'query failed: %{public}s', failure.message ?? String(failure));
        sink.onResult(null, `db query: ${failure.message ?? String(failure)}`);
      });
  }

  /** @ohos.data.preferences: returns the whole settings snapshot as a JSON object. */
  prefsLoadAll(sink: OhosPrefsSink): void {
    this.readyPrefs()
      .then(async (prefs: preferences.Preferences) => {
        const entries = await prefs.getAll() as Record<string, preferences.ValueType>;
        sink.onResult(JSON.stringify(entries), null);
      })
      .catch((failure: BusinessError) => {
        hilog.error(DOMAIN, TAG, 'prefsLoadAll failed: %{public}s', failure.message ?? String(failure));
        sink.onResult(null, `prefs loadAll: ${failure.message ?? String(failure)}`);
      });
  }

  /** @ohos.data.preferences: writes one JSON-encoded value and flushes to disk. */
  prefsPut(key: string, valueJson: string, sink: OhosPrefsSink): void {
    let parsed: Object;
    try {
      parsed = JSON.parse(valueJson) as Object;
    } catch (failure) {
      sink.onResult(null, `invalid preference value JSON for ${key}: ${String(failure)}`);
      return;
    }
    const value: preferences.ValueType = parsed as preferences.ValueType;
    if (typeof value !== 'string' && typeof value !== 'number' && typeof value !== 'boolean') {
      sink.onResult(null, `unsupported preference value type for ${key}`);
      return;
    }
    this.readyPrefs()
      .then(async (prefs: preferences.Preferences) => {
        await prefs.put(key, value);
        await prefs.flush();
        sink.onResult(null, null);
      })
      .catch((failure: BusinessError) => {
        hilog.error(DOMAIN, TAG, 'prefsPut failed: %{public}s', failure.message ?? String(failure));
        sink.onResult(null, `prefs put ${key}: ${failure.message ?? String(failure)}`);
      });
  }

  /** @ohos.data.preferences: deletes one key and flushes to disk. */
  prefsRemove(key: string, sink: OhosPrefsSink): void {
    this.readyPrefs()
      .then(async (prefs: preferences.Preferences) => {
        await prefs.delete(key);
        await prefs.flush();
        sink.onResult(null, null);
      })
      .catch((failure: BusinessError) => {
        hilog.error(DOMAIN, TAG, 'prefsRemove failed: %{public}s', failure.message ?? String(failure));
        sink.onResult(null, `prefs remove ${key}: ${failure.message ?? String(failure)}`);
      });
  }

  /** Writes decoded bytes under filesDir/<relativePath> and returns the absolute sandbox path. */
  fileWriteBase64(relativePath: string, bodyBase64: string, sink: OhosFileSink): void {
    try {
      const normalized = this.safeRelativePath(relativePath);
      const fullPath = `${this.context.filesDir}/${normalized}`;
      const slash = fullPath.lastIndexOf('/');
      if (slash > 0) {
        const dir = fullPath.substring(0, slash);
        try {
          fileIo.mkdirSync(dir, true);
        } catch (_mkdirFailure) {
          // Directory may already exist.
        }
      }
      const decoded = new util.Base64Helper().decodeSync(bodyBase64);
      const buffer = decoded.buffer.slice(decoded.byteOffset, decoded.byteOffset + decoded.byteLength);
      const file = fileIo.openSync(
        fullPath,
        fileIo.OpenMode.CREATE | fileIo.OpenMode.READ_WRITE | fileIo.OpenMode.TRUNC,
      );
      try {
        fileIo.writeSync(file.fd, buffer);
      } finally {
        fileIo.closeSync(file);
      }
      sink.onResult(fullPath, null);
    } catch (failure) {
      sink.onResult(null, String(failure));
    }
  }

  /** Deletes filesDir/<relativePath>; missing file is treated as success. */
  fileDelete(relativePath: string, sink: OhosFileSink): void {
    try {
      const fullPath = `${this.context.filesDir}/${this.safeRelativePath(relativePath)}`;
      try {
        fileIo.unlinkSync(fullPath);
      } catch (_missing) {
        // Ignore missing file.
      }
      sink.onResult(fullPath, null);
    } catch (failure) {
      sink.onResult(null, String(failure));
    }
  }

  private safeRelativePath(relativePath: string): string {
    const parts = relativePath.replace(/\\/g, '/').split('/').filter((part: string) => part.length > 0 && part !== '.' && part !== '..');
    if (parts.length === 0) {
      throw new Error('empty relative path');
    }
    return parts.join('/');
  }

  /** @ohos.multimedia.media.AVPlayer + @ohos.multimedia.avsession: fire-and-forget playback commands. */
  playerPlay(streamUrl: string, title: string, artist: string | null, coverUrl: string | null, sink: OhosPlayerEventSink): void {
    this.player.play(streamUrl, title, artist, coverUrl, sink);
  }

  playerPause(): void {
    this.player.pause();
  }

  playerResume(): void {
    this.player.resume();
  }

  playerStop(): void {
    this.player.stop();
  }

  playerSeek(positionMs: number): void {
    this.player.seek(positionMs);
  }

  playerRelease(): void {
    this.player.release();
  }

  setKeepScreenOn(enabled: boolean): void {
    window.getLastWindow(this.context)
      .then((lastWindow: window.Window) => lastWindow.setWindowKeepScreenOn(enabled))
      .catch((failure: BusinessError) => {
        hilog.warn(DOMAIN, TAG, 'setKeepScreenOn failed: %{public}s', failure.message ?? String(failure));
      });
  }

  private readyPrefs(): Promise<preferences.Preferences> {
    if (this.prefs !== undefined) {
      return Promise.resolve(this.prefs);
    }
    if (this.prefsInitPromise === undefined) {
      const options: preferences.Options = { name: PREFS_NAME };
      this.prefsInitPromise = preferences.getPreferences(this.context, options)
        .then((store: preferences.Preferences) => {
          this.prefs = store;
          hilog.info(DOMAIN, TAG, 'preferences ready: %{public}s', PREFS_NAME);
        });
    }
    return this.prefsInitPromise.then(() => {
      if (this.prefs === undefined) {
        throw new Error('Preferences not initialized');
      }
      return this.prefs;
    });
  }

  private ready(): Promise<relationalStore.RdbStore> {
    if (this.db !== undefined) {
      return Promise.resolve(this.db);
    }
    if (this.initPromise === undefined) {
      const config: relationalStore.StoreConfig = {
        name: DB_NAME,
        securityLevel: relationalStore.SecurityLevel.S1,
      };
      this.initPromise = relationalStore.getRdbStore(this.context, config)
        .then((store: relationalStore.RdbStore) => {
          this.db = store;
          hilog.info(DOMAIN, TAG, 'database ready: %{public}s', DB_NAME);
        });
    }
    return this.initPromise.then(() => {
      if (this.db === undefined) {
        throw new Error('RdbStore not initialized');
      }
      return this.db;
    });
  }
}
