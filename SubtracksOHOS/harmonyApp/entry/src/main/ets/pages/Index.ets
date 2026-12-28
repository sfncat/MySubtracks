// TODO(ohos): Replace this shell with the @cpf-kmp-cmp/compose host once
// composeApp publishes libkn.so + libkn_api.h into entry/libs/arm64-v8a and
// entry/src/main/cpp/include. The expected integration shape is:
//
//   import { Compose } from '@cpf-kmp-cmp/compose';
//   import { MainArkUIViewController } from 'libkn.so';
//
//   @Entry
//   @Component
//   struct Index {
//     build() {
//       Column() {
//         Compose({ controller: new MainArkUIViewController() })
//       }.width('100%').height('100%')
//     }
//   }
//
// Exact exported symbol names must be taken from the generated libkn_api.h and
// the @cpf-kmp-cmp/compose HAR installed by ohpm.

@Entry
@Component
struct Index {
  @State private message: string = 'subtracks · HarmonyOS shell';

  build() {
    Column() {
      Text(this.message)
        .fontSize(20)
        .fontColor('#FFFFFFFF')
    }
    .width('100%')
    .height('100%')
    .justifyContent(FlexAlign.Center)
    .backgroundColor('#FF101014')
  }
}
