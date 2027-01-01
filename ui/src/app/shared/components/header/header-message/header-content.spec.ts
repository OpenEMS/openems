import { Component, input, signal, WritableSignal } from "@angular/core";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { By } from "@angular/platform-browser";
import { provideRouter, Router } from "@angular/router";
import { ModalController } from "@ionic/angular";
import { provideTranslateService } from "@ngx-translate/core";
import { BehaviorSubject } from "rxjs";
import { Theme } from "src/app/edge/history/shared";
import { PlatFormService } from "src/app/platform.service";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { User } from "src/app/shared/jsonrpc/shared";
import { RouteService } from "src/app/shared/service/route/route.service";
import { UserService } from "src/app/shared/service/user.service";
import { CurrentData, Service } from "src/app/shared/shared";
import { environment } from "src/environments";
import { DummyConfig } from "../../edge/edgeconfig.spec";
import { FooterContentComponent } from "../../footer/content/content";
import { NavigationService } from "../../navigation/service/navigation.service";
import { NavigationId, NavigationTree } from "../../navigation/shared";
import { DataService } from "../../shared/dataservice";
import { CssFontSize, SystemStatusComponent } from "../../status/system/system-status.component";
import { AppHeaderContentComponent } from "./header-content";

@Component({
    selector: "oe-system-status",
    template: "",
})
class SystemStatusStubComponent {
    public readonly fontSize = input<CssFontSize>("xxx-large");
}

@Component({
    selector: "mini-weather",
    template: "",
})
class MiniWeatherStubComponent {
    public readonly compact = input(false);
    public readonly componentId = input<string>();
}

describe("AppHeaderContentComponent mobile identity", () => {
    let fixture: ComponentFixture<AppHeaderContentComponent>;
    let mobile: boolean;
    let currentUser: WritableSignal<User | null>;
    let currentValue: WritableSignal<CurrentData>;
    let currentNode: WritableSignal<NavigationTree | null>;
    let headerTitle: WritableSignal<{ text: string | null; useCiFont?: boolean } | null>;
    let originalBackend: typeof environment.backend;
    let originalImages: typeof environment.images;
    let element: HTMLElement;

    beforeEach(async () => {
        TestBed.resetTestingModule();
        mobile = true;
        originalBackend = environment.backend;
        originalImages = environment.images;
        Object.assign(environment, {
            backend: "OpenEMS Backend",
            images: {
                ...environment.images,
                LOGO: { LIGHT: "/assets/test-logo-light.svg", DARK: "/assets/test-logo-dark.svg" },
            },
        });
        currentUser = signal<User | null>(new User("user0", "Max Mustermann", "owner", "en", true, {}));
        currentValue = signal<CurrentData>({ allComponents: {} });
        const root = Object.assign(NavigationTree.dummy(), { id: NavigationId.ROOT });
        const live = Object.assign(NavigationTree.dummy(), { id: NavigationId.LIVE, parent: root });
        currentNode = signal<NavigationTree | null>(live);
        headerTitle = signal<{ text: string | null; useCiFont?: boolean } | null>(null);

        TestBed.overrideComponent(AppHeaderContentComponent, {
            set: {
                imports: [CommonUiModule, FooterContentComponent, SystemStatusStubComponent, MiniWeatherStubComponent],
                providers: [
                    {
                        provide: DataService,
                        useValue: { currentValue, subscribeChannels: () => {}, unsubscribeFromChannels: () => {} },
                    },
                    { provide: ModalController, useValue: {} },
                ],
            },
        });
        await TestBed.configureTestingModule({
            imports: [AppHeaderContentComponent],
            providers: [
                provideTranslateService(),
                provideRouter([]),
                {
                    provide: Service,
                    useValue: {
                        currentEdge: signal(
                            DummyConfig.dummyEdge({ edgeId: "fems321", comment: "H30, Max Mustermann" }),
                        ),
                        metadata: new BehaviorSubject({ user: currentUser() }),
                        getIsSmartphoneResolution: () => mobile,
                    },
                },
                {
                    provide: UserService,
                    useValue: { currentUser, getValidBrowserTheme: () => "light" },
                },
                {
                    provide: PlatFormService,
                    useValue: { getDevice: () => ({ isSmartphone: () => mobile }) },
                },
                { provide: RouteService, useValue: { currentUrl: signal("/device/fems321/live") } },
                {
                    provide: NavigationService,
                    useValue: {
                        currentNode,
                        position: () => (mobile ? "bottom" : "left"),
                        headerTitle,
                    },
                },
            ],
        }).compileComponents();
    });

    afterEach(() => {
        Object.assign(environment, { backend: originalBackend, images: originalImages });
    });

    function render(): void {
        fixture = TestBed.createComponent(AppHeaderContentComponent);
        fixture.detectChanges();
        element = fixture.nativeElement;
    }

    it("shows compact footer identity and all-systems navigation on mobile without a status message", () => {
        render();

        const footer: HTMLElement | null = element.querySelector("oe-footer-content");
        expect(footer?.shadowRoot?.querySelector("span")?.textContent?.trim()).toBe("fems321, H30, Max Mustermann");
        expect(footer?.shadowRoot?.querySelector("a")).toBeNull();
        expect(element.querySelector("img")).toBeNull();

        const navigate = spyOn(TestBed.inject(Router), "navigate").and.resolveTo(true);
        fixture.debugElement.query(By.css("ion-button")).triggerEventHandler("click");
        expect(navigate).toHaveBeenCalledOnceWith(["/overview"]);
    });

    it("shows the theme logo instead for a single-system user on mobile", () => {
        currentUser.set(new User("user0", "Max Mustermann", "owner", "en", false, {}));
        render();

        expect(element.querySelector("img")?.getAttribute("src")).toBe(environment.images.LOGO.LIGHT);
        expect(element.querySelector("oe-footer-content")).toBeNull();
        expect(element.querySelector("ion-button")).toBeNull();
    });

    it("updates the mobile header when the current user changes", () => {
        render();
        currentUser.set(new User("user0", "Max Mustermann", "owner", "en", false, {}));
        fixture.detectChanges();

        expect(element.querySelector("oe-footer-content")).toBeNull();
        expect(element.querySelector("img")).not.toBeNull();
    });

    it("replaces the mobile identity row with back navigation when entering a nested page", () => {
        render();
        const details = Object.assign(NavigationTree.dummy(), { id: "details", parent: currentNode() });
        currentNode.set(details);
        fixture.detectChanges();

        expect(element.querySelector("oe-footer-content")).toBeNull();
        expect(element.querySelector("img")).toBeNull();
        expect(element.querySelector("ion-button.custom-menu-button")).not.toBeNull();
    });

    it("uses the dark theme logo for a single-system user", () => {
        currentUser.set(new User("user0", "Max Mustermann", "owner", "en", false, {}));
        spyOn(TestBed.inject(UserService), "getValidBrowserTheme").and.returnValue(Theme.DARK);
        render();

        expect(element.querySelector("img")?.getAttribute("src")).toBe(environment.images.LOGO.DARK);
    });

    it("handles a user that has not loaded yet", () => {
        currentUser.set(null);
        render();

        expect(element.querySelector("oe-footer-content")).toBeNull();
        expect(element.querySelector("img")).toBeNull();
    });

    it("preserves the desktop header logo when a status message is displayed", () => {
        mobile = false;
        currentValue.set({ allComponents: { [SystemStatusComponent.SUM_STATE_CHANNEL.toString()]: 0 } });
        render();

        expect(element.querySelector("oe-footer-content")).toBeNull();
        expect(element.querySelector("img")?.getAttribute("src")).toBe(environment.images.LOGO.LIGHT);
        expect(element.textContent).not.toContain("MENU.OVERVIEW");
    });

    it("shows only the theme logo on desktop without a status message", () => {
        mobile = false;
        render();

        expect(element.querySelector("img")?.getAttribute("src")).toBe(environment.images.LOGO.LIGHT);
        expect(element.querySelector("oe-footer-content")).toBeNull();
        expect(element.querySelector("ion-button")).toBeNull();
    });

    it("places compact weather in the same mobile row as the status message and checkmark", () => {
        currentValue.set({ allComponents: { [SystemStatusComponent.SUM_STATE_CHANNEL.toString()]: 0 } });
        render();

        const weather = fixture.debugElement.query(By.directive(MiniWeatherStubComponent));
        expect(weather).not.toBeNull();
        expect(weather.injector.get(MiniWeatherStubComponent).compact()).toBeTrue();
        expect(weather.injector.get(MiniWeatherStubComponent).componentId()).toBe("weather0");

        const weatherElement: HTMLElement = weather.nativeElement;
        const row = weatherElement.closest("ion-row");
        expect(row?.querySelector("oe-system-status")).not.toBeNull();
        expect(row?.querySelector("ion-label span")).not.toBeNull();
    });

    it("does not add weather to desktop or pages without a live status message", () => {
        render();
        expect(element.querySelector("mini-weather")).toBeNull();

        mobile = false;
        currentValue.set({ allComponents: { [SystemStatusComponent.SUM_STATE_CHANNEL.toString()]: 0 } });
        fixture.detectChanges();
        expect(element.querySelector("mini-weather")).toBeNull();
    });

    it("preserves the full footer content by default", () => {
        const footerFixture = TestBed.createComponent(FooterContentComponent);
        footerFixture.detectChanges();
        const footer: HTMLElement = footerFixture.nativeElement;

        expect(footer.shadowRoot?.textContent).toContain("H30, Max Mustermann |");
        expect(footer.shadowRoot?.textContent).toContain("fems321");
        expect(footer.shadowRoot?.querySelector("a")?.textContent).toContain("Version 2023.3.5");
        expect(footer.shadowRoot?.querySelector("a")?.getAttribute("href")).toBe("/device/fems321/settings/system");
    });

    it("keeps the CI-font header title and logo in a single header row on desktop", () => {
        mobile = false;
        headerTitle.set({ text: "Schedule", useCiFont: true });
        render();

        const topLevelRows = element.querySelectorAll(":scope > ion-grid > ion-row");
        expect(topLevelRows.length).toBe(1);
        expect(topLevelRows[0].querySelector("img")?.getAttribute("src")).toBe(environment.images.LOGO.LIGHT);

        const label: HTMLElement | null = topLevelRows[0].querySelector("ion-label");
        expect(label?.querySelector("span")?.textContent?.trim()).toBe("Schedule");
        expect(label?.classList.contains("ion-text-nowrap")).toBeTrue();
        expect(label?.classList.contains("ion-text-wrap")).toBeFalse();
    });

    it("keeps the two-row header and wrapped CI-font title on mobile", () => {
        mobile = true;
        headerTitle.set({ text: "Self-consumption optimization", useCiFont: true });
        render();

        const topLevelRows = element.querySelectorAll(":scope > ion-grid > ion-row");
        expect(topLevelRows.length).toBe(2);

        const label: HTMLElement | null = topLevelRows[1].querySelector("ion-label");
        expect(label?.classList.contains("ion-text-wrap")).toBeTrue();
        expect(label?.classList.contains("ion-text-nowrap")).toBeFalse();
    });
});
