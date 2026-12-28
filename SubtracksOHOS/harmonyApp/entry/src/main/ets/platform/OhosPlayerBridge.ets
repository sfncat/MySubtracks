import { common, wantAgent, WantAgent } from '@kit.AbilityKit';
import { audio } from '@kit.AudioKit';
import { avSession } from '@kit.AVSessionKit';
import { backgroundTaskManager } from '@kit.BackgroundTasksKit';
import { media } from '@kit.MediaKit';
import { BusinessError } from '@kit.BasicServicesKit';
import { hilog } from '@kit.PerformanceAnalysisKit';

const PLAYER_DOMAIN: number = 0x5342;
const PLAYER_TAG: string = 'SubtracksPlayerBridge';
const SESSION_TAG: string = 'Subtracks';

/** Shape mirrors Kotlin @KNExportInterface OhosPlayerEventSink. */
export interface OhosPlayerEventSink {
  onEvent(eventJson: string): void;
}

/**
 * @ohos.multimedia.media.AVPlayer state machine + @ohos.multimedia.avsession media session.
 * Commands arrive from Kotlin; state/progress/errors and AVSession control commands are pushed
 * back through the persistent [OhosPlayerEventSink] supplied on play().
 */
export class OhosPlayerBridge {
  private readonly context: common.UIAbilityContext;
  private avPlayer: media.AVPlayer | undefined = undefined;
  private session: avSession.AVSession | undefined = undefined;
  private sessionInitPromise: Promise<void> | undefined = undefined;
  private sink: OhosPlayerEventSink | undefined = undefined;
  private generation: number = 0;
  private positionMs: number = 0;
  private durationMs: number = 0;
  private currentAssetId: string = '';
  private backgroundTaskActive: boolean = false;
  private backgroundTaskChain: Promise<void> = Promise.resolve();

  constructor(context: common.UIAbilityContext) {
    this.context = context;
    this.registerContinuousTaskCancelListener();
  }

  private registerContinuousTaskCancelListener(): void {
    // API 15+: the system may cancel the continuous task (e.g. user clears the notification or
    // audio is interrupted). Keep our local flag in sync so playback can re-request it.
    try {
      backgroundTaskManager.on('continuousTaskCancel', (_info: backgroundTaskManager.ContinuousTaskCancelInfo) => {
        this.backgroundTaskActive = false;
      });
    } catch (failure: BusinessError) {
      hilog.warn(PLAYER_DOMAIN, PLAYER_TAG, 'continuousTaskCancel listen: %{public}s', String(failure));
    }
  }

  /**
   * Serialize start/stop so rapid pause→play transitions never issue overlapping requests
   * (a UIAbility supports only one continuous task at a time on API <= 20).
   */
  private requestBackgroundTask(active: boolean): void {
    this.backgroundTaskChain = this.backgroundTaskChain
      .then(() => this.applyBackgroundTask(active))
      .catch((failure: BusinessError) => {
        hilog.warn(PLAYER_DOMAIN, PLAYER_TAG, 'background task: %{public}s', failure.message ?? String(failure));
      });
  }

  private async applyBackgroundTask(active: boolean): Promise<void> {
    if (active === this.backgroundTaskActive) {
      return;
    }
    if (!active) {
      this.backgroundTaskActive = false;
      await backgroundTaskManager.stopBackgroundRunning(this.context);
      return;
    }
    const wantInfo: wantAgent.WantAgentInfo = {
      wants: [
        {
          bundleName: this.context.abilityInfo.bundleName,
          abilityName: this.context.abilityInfo.name,
        },
      ],
      actionType: wantAgent.OperationType.START_ABILITY,
      requestCode: 0,
      actionFlags: [wantAgent.WantAgentFlags.UPDATE_PRESENT_FLAG],
    };
    const agent: WantAgent = await wantAgent.getWantAgent(wantInfo);
    await backgroundTaskManager.startBackgroundRunning(
      this.context,
      backgroundTaskManager.BackgroundMode.AUDIO_PLAYBACK,
      agent,
    );
    this.backgroundTaskActive = true;
  }

  play(streamUrl: string, title: string, artist: string | null, coverUrl: string | null, sink: OhosPlayerEventSink): void {
    this.sink = sink;
    const gen: number = ++this.generation;
    this.positionMs = 0;
    this.durationMs = 0;
    this.currentAssetId = streamUrl;

    this.teardownPlayer()
      .then(() => media.createAVPlayer())
      .then(async (player: media.AVPlayer) => {
        if (gen !== this.generation) {
          await player.release();
          return;
        }
        this.avPlayer = player;
        this.registerPlayerCallbacks(player, gen, title, artist ?? '', coverUrl ?? '');
        // StreamUsage.MUSIC follows system audio focus policy; set before url to avoid focus mismatch.
        try {
          player.audioRendererInfo = {
            usage: audio.StreamUsage.STREAM_USAGE_MUSIC,
            rendererFlags: 0,
          };
        } catch (failure: BusinessError) {
          hilog.warn(PLAYER_DOMAIN, PLAYER_TAG, 'audioRendererInfo: %{public}s', String(failure));
        }
        // Assigning url moves AVPlayer to 'initialized'; stateChange callback drives prepare().
        player.url = streamUrl;
      })
      .catch((failure: BusinessError) => {
        if (gen !== this.generation) {
          return;
        }
        hilog.error(PLAYER_DOMAIN, PLAYER_TAG, 'createAVPlayer failed: %{public}s', failure.message ?? String(failure));
        this.emitError(failure.message ?? String(failure));
      });
  }

  pause(): void {
    this.guardPlayer('pause', (player: media.AVPlayer) => player.pause());
  }

  resume(): void {
    this.guardPlayer('play', (player: media.AVPlayer) => player.play());
  }

  stop(): void {
    const player = this.avPlayer;
    if (player === undefined) {
      return;
    }
    player.stop()
      .catch((failure: BusinessError) => {
        hilog.warn(PLAYER_DOMAIN, PLAYER_TAG, 'stop: %{public}s', failure.message ?? String(failure));
      })
      .finally(() => {
        this.syncSessionState(avSession.PlaybackState.PLAYBACK_STATE_STOP);
      });
  }

  seek(positionMs: number): void {
    this.guardPlayer('seek', (player: media.AVPlayer) => player.seek(positionMs));
  }

  release(): void {
    this.generation++;
    this.requestBackgroundTask(false);
    this.teardownPlayer();
    this.session?.destroy()
      .catch((failure: BusinessError) => {
        hilog.warn(PLAYER_DOMAIN, PLAYER_TAG, 'session destroy: %{public}s', String(failure));
      });
    this.session = undefined;
    this.sessionInitPromise = undefined;
    this.sink = undefined;
  }

  private guardPlayer(action: string, invoke: (player: media.AVPlayer) => Promise<void>): void {
    const player = this.avPlayer;
    if (player === undefined) {
      return;
    }
    invoke(player).catch((failure: BusinessError) => {
      hilog.warn(PLAYER_DOMAIN, PLAYER_TAG, '%{public}s: %{public}s', action, failure.message ?? String(failure));
      this.emitError(`${action}: ${failure.message ?? String(failure)}`);
    });
  }

  private async teardownPlayer(): Promise<void> {
    const player = this.avPlayer;
    this.avPlayer = undefined;
    if (player === undefined) {
      return;
    }
    try {
      if (player.state !== 'released') {
        await player.release();
      }
    } catch (failure: BusinessError) {
      hilog.warn(PLAYER_DOMAIN, PLAYER_TAG, 'release: %{public}s', String(failure));
    }
  }

  private registerPlayerCallbacks(
    player: media.AVPlayer,
    gen: number,
    title: string,
    artist: string,
    coverUrl: string,
  ): void {
    // stateChange and error MUST be registered in 'idle' before assigning url.
    player.on('stateChange', (state: string, _reason: media.StateChangeReason) => {
      if (gen !== this.generation) {
        return;
      }
      switch (state) {
        case 'initialized':
          player.prepare().catch((failure: BusinessError) => this.emitError(`prepare: ${failure.message ?? String(failure)}`));
          break;
        case 'prepared':
          player.play().catch((failure: BusinessError) => this.emitError(`play: ${failure.message ?? String(failure)}`));
          break;
        case 'playing':
          this.emitState('playing');
          this.syncSessionState(avSession.PlaybackState.PLAYBACK_STATE_PLAY);
          // AUDIO_PLAYBACK continuous task must be requested while media is actively playing,
          // otherwise the system suspends the app once it goes to background.
          this.requestBackgroundTask(true);
          break;
        case 'paused':
          this.emitState('paused');
          this.syncSessionState(avSession.PlaybackState.PLAYBACK_STATE_PAUSE);
          this.requestBackgroundTask(false);
          break;
        case 'completed':
          this.emitState('completed');
          this.syncSessionState(avSession.PlaybackState.PLAYBACK_STATE_STOP);
          this.requestBackgroundTask(false);
          break;
        case 'stopped':
          this.emitState('stopped');
          this.requestBackgroundTask(false);
          player.reset().catch((failure: BusinessError) => {
            hilog.warn(PLAYER_DOMAIN, PLAYER_TAG, 'reset: %{public}s', String(failure));
          });
          break;
        case 'idle':
          this.emitState('idle');
          break;
        case 'released':
          this.emitState('released');
          break;
        case 'error':
          this.emitState('error');
          break;
        default:
          hilog.info(PLAYER_DOMAIN, PLAYER_TAG, 'state: %{public}s', state);
          break;
      }
    });

    player.on('error', (err: BusinessError) => {
      if (gen !== this.generation) {
        return;
      }
      hilog.error(PLAYER_DOMAIN, PLAYER_TAG, 'AVPlayer error %{public}d: %{public}s', err.code, err.message);
      this.emitError(`AVPlayer ${err.code}: ${err.message}`);
      try {
        player.reset();
      } catch (failure: BusinessError) {
        hilog.warn(PLAYER_DOMAIN, PLAYER_TAG, 'reset after error: %{public}s', String(failure));
      }
    });

    player.on('timeUpdate', (time: number) => {
      if (gen !== this.generation) {
        return;
      }
      this.positionMs = time;
      this.emitProgress();
    });

    player.on('durationUpdate', (duration: number) => {
      if (gen !== this.generation) {
        return;
      }
      this.durationMs = duration;
      this.emitProgress();
      this.readySession()
        .then((session: avSession.AVSession) => {
          const metadata: avSession.AVMetadata = {
            assetId: this.currentAssetId,
            title: title,
            artist: artist,
            mediaImage: coverUrl,
            duration: duration,
          };
          return session.setAVMetadata(metadata);
        })
        .catch((failure: BusinessError) => {
          hilog.warn(PLAYER_DOMAIN, PLAYER_TAG, 'setAVMetadata: %{public}s', String(failure));
        });
    });

    player.on('audioInterrupt', (info: audio.InterruptEvent) => {
      if (gen !== this.generation) {
        return;
      }
      hilog.info(PLAYER_DOMAIN, PLAYER_TAG, 'audioInterrupt hint: %{public}d', info.hintType);
      switch (info.hintType) {
        case audio.InterruptHint.INTERRUPT_HINT_PAUSE:
        case audio.InterruptHint.INTERRUPT_HINT_STOP:
          this.emitState('paused');
          this.syncSessionState(avSession.PlaybackState.PLAYBACK_STATE_PAUSE);
          this.requestBackgroundTask(false);
          break;
        case audio.InterruptHint.INTERRUPT_HINT_RESUME:
          if (player.state === 'paused' || player.state === 'prepared' || player.state === 'completed') {
            this.guardPlayer('play', (p: media.AVPlayer) => p.play());
          }
          break;
        default:
          break;
      }
    });
  }

  private readySession(): Promise<avSession.AVSession> {
    if (this.session !== undefined) {
      return Promise.resolve(this.session);
    }
    if (this.sessionInitPromise === undefined) {
      this.sessionInitPromise = avSession.createAVSession(this.context, SESSION_TAG, 'audio')
        .then(async (session: avSession.AVSession) => {
          this.session = session;
          this.registerSessionCommands(session);
          await session.activate();
          hilog.info(PLAYER_DOMAIN, PLAYER_TAG, 'AVSession activated');
        });
    }
    return this.sessionInitPromise.then(() => {
      if (this.session === undefined) {
        throw new Error('AVSession not initialized');
      }
      return this.session;
    });
  }

  private registerSessionCommands(session: avSession.AVSession): void {
    session.on('play', () => this.emitCommand('play'));
    session.on('pause', () => this.emitCommand('pause'));
    session.on('stop', () => this.emitCommand('stop'));
    session.on('playPrevious', () => this.emitCommand('previous'));
    session.on('playNext', () => this.emitCommand('next'));
    session.on('seek', (time: number) => {
      this.positionMs = time;
      this.guardPlayer('seek', (player: media.AVPlayer) => player.seek(time));
    });
  }

  private syncSessionState(state: avSession.PlaybackState): void {
    this.readySession()
      .then((session: avSession.AVSession) => {
        const playbackState: avSession.AVPlaybackState = {
          state: state,
          position: {
            elapsedTime: this.positionMs,
            updateTime: new Date().getTime(),
          },
        };
        return session.setAVPlaybackState(playbackState);
      })
      .catch((failure: BusinessError) => {
        hilog.warn(PLAYER_DOMAIN, PLAYER_TAG, 'setAVPlaybackState: %{public}s', String(failure));
      });
  }

  private emitEvent(event: Record<string, string | number>): void {
    const sink = this.sink;
    if (sink === undefined) {
      return;
    }
    try {
      sink.onEvent(JSON.stringify(event));
    } catch (failure: BusinessError) {
      hilog.error(PLAYER_DOMAIN, PLAYER_TAG, 'event callback: %{public}s', String(failure));
    }
  }

  private emitState(state: string): void {
    this.emitEvent({ type: 'state', state: state });
  }

  private emitProgress(): void {
    this.emitEvent({ type: 'progress', positionMs: this.positionMs, durationMs: this.durationMs });
  }

  private emitError(message: string): void {
    this.emitEvent({ type: 'error', message: message });
  }

  private emitCommand(command: string): void {
    this.emitEvent({ type: 'command', command: command });
  }
}
