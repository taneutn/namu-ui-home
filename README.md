# namuhome

태블릿과 휴대폰에서 쓰는 개인용 Android 홈 런처입니다. Android 8.0 이상에서 설치할 수 있습니다. 이전 이름은 Galaxy Home Trial이며, 기존 설치본은 앱 안의 업데이트로 이어서 올릴 수 있습니다.

- 최신 APK: [apk/namuhome-1.33.apk](apk/namuhome-1.33.apk)
- 1.10부터는 앱이 `update.json`을 확인해 새 버전을 알려줍니다.

삼성전자와 관련이 없는 비공식 앱입니다.

## 소스

소스는 [source](source) 폴더에 있습니다. JDK 17 이상과 Android SDK 37이 필요합니다.

```
cd source
./gradlew assembleDebug
```

배포용 서명 키는 들어 있지 않습니다. 직접 빌드한 APK는 서명이 달라서, 배포된 앱 위에 덮어쓸 수 없습니다.
