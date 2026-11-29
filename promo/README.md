# KapiKluska — pakiet produkcji filmu promocyjnego

Ten katalog przygotowuje film promocyjny na podstawie **zasobów znajdujących się już w repozytorium**. Nie korzysta z losowych makiet ani zewnętrznych zdjęć stockowych.

## Źródła obrazu
- `app/src/main/res/drawable/img_wms_hero_banner_1790634552699.jpg`
- `app/src/main/res/drawable/img_scanner_hud_1790634564601.jpg`
- `app/src/main/res/drawable/kapi_logo_1786182765079.jpg`
- `app/src/main/res/drawable/kapikluska_logo_1787079996922.jpg`
- `app/src/test/screenshots/greeting.png` (jeśli dostępny i możliwy do odczytu)

## Renderowanie
Workflow GitHub Actions **KapiKluska Promo Video** generuje MP4 1920×1080, 25 FPS, z polską narracją syntetyczną eSpeak-NG i zapisuje plik jako artefakt do pobrania.

Uruchomienie: Actions → KapiKluska Promo Video → Run workflow.

## Ważne ograniczenie
Repozytorium zawiera grafiki aplikacji i co najmniej jeden zrzut testowy, ale nie należy utożsamiać grafiki promocyjnej z pełnym nagraniem ekranów wszystkich funkcji. Film wykorzystuje wyłącznie dostępne materiały i opisuje funkcje potwierdzone przez właściciela aplikacji. Przed publikacją należy obejrzeć MP4 i potwierdzić, że kadry interfejsu odpowiadają aktualnej wersji APK.

Film nie jest uruchamiany automatycznie przy każdym commicie. Render wykonuje się ręcznie, aby nie obciążać CI.
