import { AbilityConstant, common, UIAbility, Want } from '@kit.AbilityKit';
import { backgroundTaskManager } from '@kit.BackgroundTasksKit';
import { BusinessError } from '@kit.BasicServicesKit';
import { hilog } from '@kit.PerformanceAnalysisKit';
import { window } from '@kit.ArkUI';
import kn from 'libentry.so';
import { OhosPlatformBridgeImpl } from '../platform/OhosPlatformBridge';

const DOMAIN: number = 0x5342;
const TAG: string = 'SubtracksEntryAbility';

export default class EntryAbility extends UIAbility {
  private bridge: OhosPlatformBridgeImpl | undefined = undefined;

  onCreate(want: Want, launchParam: AbilityConstant.LaunchParam): void {
    hilog.info(DOMAIN, TAG, 'onCreate');
    // Install the HTTP, SQLite, Preferences and AVPlayer/AVSession services before Kotlin runs.
    this.bridge = new OhosPlatformBridgeImpl(this.context as common.UIAbilityContext);
    kn.installOhosPlatformServices(this.bridge);
  }

  onDestroy(): void {
    hilog.info(DOMAIN, TAG, 'onDestroy');
    this.bridge?.playerRelease();
    this.bridge = undefined;
    // Belt-and-braces: ensure the continuous task is released even if no active playback exists.
    backgroundTaskManager.stopBackgroundRunning(this.context)
      .catch((failure: BusinessError) => {
        hilog.warn(DOMAIN, TAG, 'stopBackgroundRunning: %{public}s', failure.message ?? String(failure));
      });
  }

  onWindowStageCreate(windowStage: window.WindowStage): void {
    hilog.info(DOMAIN, TAG, 'onWindowStageCreate');
    // TODO(ohos): forward lifecycle events to the CMP/ArkUI bridge controller
    // (onPageShow / onPageHide must be propagated under fusion-renderer).
    windowStage.loadContent('pages/Index', (err: BusinessError) => {
      if (err.code) {
        hilog.error(DOMAIN, TAG, 'loadContent failed: %{public}d %{public}s', err.code, err.message);
      }
    });
  }

  onWindowStageDestroy(): void {
    hilog.info(DOMAIN, TAG, 'onWindowStageDestroy');
  }

  onForeground(): void {
    hilog.info(DOMAIN, TAG, 'onForeground');
  }

  onBackground(): void {
    hilog.info(DOMAIN, TAG, 'onBackground');
  }
}
