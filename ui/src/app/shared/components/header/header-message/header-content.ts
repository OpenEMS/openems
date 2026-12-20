import { ChangeDetectionStrategy, Component, computed, effect, ElementRef, forwardRef, inject, signal, untracked, viewChild, } from "@angular/core";
import { Router } from "@angular/router";
import { ModalController } from "@ionic/angular";
import { TranslateService } from "@ngx-translate/core";
import { v4 as uuidv4 } from "uuid";

import { MiniWeatherComponent } from "src/app/edge/live/common/weather/mini-widget/mini-widget";
import { LiveDataService } from "src/app/edge/live/livedataservice";
import { PlatFormService } from "src/app/platform.service";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { RouteService } from "src/app/shared/service/route/route.service";
import { UserService } from "src/app/shared/service/user.service";
import { Service } from "src/app/shared/shared";
import { TutorialTargetId } from "src/app/shared/tour/tutorial-target-id";
import { Language } from "src/app/shared/type/language";
import { TSignalValue } from "src/app/shared/type/utility";
import { ArrayUtils } from "src/app/shared/utils/array/array.utils";
import { StringUtils } from "src/app/shared/utils/string/string.utils";
import { environment } from "src/environments";
import { FooterContentComponent } from "../../footer/content/content";
import { NavigationService } from "../../navigation/service/navigation.service";
import { NavigationId } from "../../navigation/shared";
import { OeImageComponent } from "../../oe-img/oe-img";
import { DataService } from "../../shared/dataservice";
import { StatusSingleComponent } from "../../status/single/status.component";
import { SystemStatusComponent } from "../../status/system/system-status.component";
import cz from "./i18n/cz.json";
import de from "./i18n/de.json";
import en from "./i18n/en.json";
import es from "./i18n/es.json";
import fr from "./i18n/fr.json";
import ja from "./i18n/ja.json";
import lt from "./i18n/lt.json";
import nl from "./i18n/nl.json";
import sv from "./i18n/sv.json";

@Component({
    selector: "oe-header-message",
    imports: [CommonUiModule, SystemStatusComponent, FooterContentComponent, forwardRef(() => MiniWeatherComponent)],
    templateUrl: "./header-content.html",
    changeDetection: ChangeDetectionStrategy.Eager,
    providers: [{ provide: DataService, useClass: LiveDataService }],
    styles: [
        `
            ion-item#status-icon-standalone::part(inner) {
                padding-inline-end: 0 !important;
            }
        `,
    ],
})
export class AppHeaderContentComponent {
    private message = signal<string | null>(null);
    private isSmartphone = signal<boolean>(false);
    private image: OeImageComponent["img"] | null = null;
    private readonly service = inject(Service);
    private readonly navigationService = inject(NavigationService);
    private readonly router = inject(Router);

    private readonly parentNode = computed(() => {
        const parentNode = this.navigationService.currentNode()?.parent ?? null;
        if (parentNode?.parent == null) {
            return null;
        }
        return parentNode ?? null;
    });

    private readonly canUserSeeAllSystemsNavigation = computed(() => {
        const currentUser = this.userService.currentUser();
        return (currentUser?.hasMultipleEdges && this.service.getIsSmartphoneResolution()) ?? false;
    });

    private readonly showHeader = computed(() => {
        return this.navigationService.currentNode()?.parent?.id == NavigationId.ROOT;
    });

    private readonly titleText = viewChild<ElementRef<HTMLElement>>("titleText");
    private readonly liveDataService = inject(DataService);
    private readonly translate = inject(TranslateService);
    private readonly platFormService = inject(PlatFormService);
    private readonly userService = inject(UserService);
    private readonly routeService = inject(RouteService);
    private readonly modalCtrl = inject(ModalController);

    private readonly tutorialTargetId = TutorialTargetId;

    constructor() {
        this.isSmartphone.set(this.platFormService.getDevice().isSmartphone());
        Language.normalizeAdditionalTranslationFiles({
            cs: cz,
            de: de,
            en: en,
            es: es,
            fr: fr,
            ja: ja,
            lt: lt,
            nl: nl,
            sv: sv,
        }).then((translations) => {
            for (const { lang, translation, shouldMerge } of translations) {
                this.translate.setTranslation(lang, translation, shouldMerge);
            }
        });

        effect(() => {
            const currentUser = this.userService.currentUser();
            if (currentUser == null) {
                return;
            }

            const imageUrl =
                this.userService.getValidBrowserTheme(currentUser.getThemeFromSettings()) === "dark"
                    ? environment.images.LOGO.DARK
                    : environment.images.LOGO.LIGHT;
            this.image = { url: imageUrl };
        });

        effect((onCleanup) => {
            const currentEdge = this.service.currentEdge();

            if (currentEdge == null) {
                return;
            }

            untracked(() => {
                this.liveDataService.subscribeChannels(
                    [SystemStatusComponent.SUM_STATE_CHANNEL],
                    currentEdge,
                    uuidv4(),
                );
            });

            onCleanup(() => {
                this.liveDataService.unsubscribeFromChannels([SystemStatusComponent.SUM_STATE_CHANNEL]);
            });
        });

        effect((onCleanup) => {
            // Re-fit whenever the title changes
            this.navigationService.headerTitle();
            const element = this.titleText()?.nativeElement;
            if (element == null) {
                return;
            }
            let lastWidth: number | null = null;
            const observer = new ResizeObserver(([entry]) => {
                // Shrinking the font or wrapping changes the height only, which must not trigger another fit
                if (entry == null || entry.contentRect.width === lastWidth) {
                    return;
                }
                lastWidth = entry.contentRect.width;
                AppHeaderContentComponent.shrinkLongestWordToFit(element);
            });
            observer.observe(element);
            // The CI web font may load after the first measurement and is wider than the fallback font
            let isActive = true;
            void document.fonts?.ready.then(() => {
                if (isActive) {
                    AppHeaderContentComponent.shrinkLongestWordToFit(element);
                }
            });
            onCleanup(() => {
                isActive = false;
                observer.disconnect();
            });
        });

        effect(() => {
            const currentValue = this.liveDataService.currentValue();

            const showMessage = StringUtils.isInArr(this.navigationService.position(), ["bottom", "left"]);
            if (ArrayUtils.getLastSafely(StringUtils.splitBy(this.routeService.currentUrl(), "/") ?? []) === "live") {
                this.setChannelValueToSumState(currentValue, showMessage);
                return;
            }

            this.setChannelValueToSumState(null, showMessage);
        });
    }

    /**
     * The title wraps between words only. If a single word is still wider than the header (e.g. "Systemeinstellungen"
     * in the wide CI font on a smartphone), the font size is reduced until that word fits, instead of breaking it in
     * the middle.
     *
     * @param element The title block element
     */
    private static shrinkLongestWordToFit(element: HTMLElement): void {
        element.style.fontSize = "";
        const availableWidth = element.clientWidth;
        const requiredWidth = element.scrollWidth;
        if (availableWidth <= 0 || requiredWidth <= availableWidth) {
            return;
        }
        const baseFontSize = parseFloat(getComputedStyle(element).fontSize);
        element.style.fontSize = `${Math.floor((baseFontSize * availableWidth) / requiredWidth)}px`;
    }

    private setChannelValueToSumState(
        channelValue: TSignalValue<DataService["currentValue"]> | null,
        show: boolean = true,
    ) {
        if (!show) {
            this.message.set(null);
            return;
        }

        const key = (function (): string | null {
            switch (channelValue?.allComponents[SystemStatusComponent.SUM_STATE_CHANNEL.toString()]) {
                case 0:
                    return "SYSTEM_STATUS_MESSAGE.OK";
                case 1:
                    return "SYSTEM_STATUS_MESSAGE.INFO";
                case 2:
                    return "SYSTEM_STATUS_MESSAGE.WARNING";
                case 3:
                    return "SYSTEM_STATUS_MESSAGE.FAULT";
                default:
                    return null;
            }
        })();

        const message = key ? this.translate.instant(key) : null;
        this.message.set(message != null && this.isSmartphone() ? message.replace("\n", "<br/>") : message);
    }

    private async presentSingleStatusModal() {
        const modal = await this.modalCtrl.create({
            component: StatusSingleComponent,
        });
        return await modal.present();
    }
}
