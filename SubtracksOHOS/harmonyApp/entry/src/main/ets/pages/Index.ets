import { ArkUIViewController, Compose } from '@cpf-kmp-cmp/compose';
import { hilog } from '@kit.PerformanceAnalysisKit';
import kn, { MainArkUIViewController } from 'libentry.so';

@Entry
@Component
struct Index {
  private controller: ArkUIViewController = MainArkUIViewController();

  build() {
    Stack() {
      Compose({
        controller: this.controller,
        libraryName: 'entry',
        onBackPressed: () => false,
      }).width('100%').height('100%')
    }
    .width('100%')
    .height('100%')
  }

  onPageShow() {
    this.controller.onPageShow();
  }

  onPageHide() {
    this.controller.onPageHide();
  }

  onBackPress(): boolean | void {
    const handled: number = kn.handleBackNavigation();
    hilog.info(0x0000, 'SubtracksBack', 'onBackPress handled=%{public}d', handled);
    if (handled === 1) {
      return true;
    }
    return this.controller.onBackPress();
  }
}
