import { ArkUIViewController, Compose } from '@cpf-kmp-cmp/compose';
import { MainArkUIViewController } from 'libentry.so';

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
    return this.controller.onBackPress();
  }
}
