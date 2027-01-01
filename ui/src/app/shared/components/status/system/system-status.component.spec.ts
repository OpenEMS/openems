import { Component, signal, WritableSignal } from "@angular/core";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { IonicModule } from "@ionic/angular";
import { CurrentData as EdgeCurrentData } from "src/app/shared/components/edge/currentdata";
import { DummyConfig } from "src/app/shared/components/edge/edgeconfig.spec";
import { Edge, Service, Websocket } from "src/app/shared/shared";
import { NavigationService } from "../../navigation/service/navigation.service";
import { SystemStatusComponent } from "./system-status.component";

type NavigationPosition = "left" | "bottom" | "disabled" | null;

@Component({
    selector: "test-host",
    imports: [SystemStatusComponent],
    template: `
        @if (position() === "left" || position() === "bottom") {
            <div class="new-nav">
                <oe-system-status></oe-system-status>
            </div>
        }
        @if (position() === "disabled" || position() === null) {
            <div class="old-nav">
                <oe-system-status></oe-system-status>
            </div>
        }
    `,
})
class TestHostComponent {
    public readonly position: WritableSignal<NavigationPosition> = signal<NavigationPosition>("left");
}

describe("SystemStatusComponent", () => {
    const SUM_STATE = SystemStatusComponent.SUM_STATE_CHANNEL.toString();

    let fixture: ComponentFixture<TestHostComponent>;
    let edge0: Edge;
    let currentEdge: WritableSignal<Edge | null>;
    let position: WritableSignal<NavigationPosition>;

    const emitCurrentData = (edge: Edge, channels: Record<string, unknown>) =>
        edge.currentData.next(new EdgeCurrentData(channels));
    const queryIcon = (selector = "ion-button ion-icon"): HTMLIonIconElement | null =>
        fixture.nativeElement.querySelector(selector);
    const renderView = () => {
        fixture.detectChanges();
        fixture.detectChanges();
    };
    const switchNavigationPosition = (next: NavigationPosition) => {
        position.set(next);
        fixture.componentInstance.position.set(next);
        renderView();
    };

    beforeEach(async () => {
        TestBed.resetTestingModule();
        edge0 = DummyConfig.dummyEdge({ edgeId: "edge0" });
        currentEdge = signal<Edge | null>(edge0);
        position = signal<NavigationPosition>("left");

        await TestBed.configureTestingModule({
            imports: [TestHostComponent, IonicModule.forRoot()],
            providers: [
                { provide: Service, useValue: { currentEdge, getCurrentEdge: () => Promise.resolve(edge0) } },
                { provide: Websocket, useValue: { sendRequest: () => Promise.resolve({ result: { payload: {} } }) } },
                { provide: NavigationService, useValue: { position } },
            ],
        }).compileComponents();

        fixture = TestBed.createComponent(TestHostComponent);
    });

    it("keeps showing the status icon across navigation position switches", () => {
        emitCurrentData(edge0, { [SUM_STATE]: 0 });

        switchNavigationPosition("left");
        expect(queryIcon(".new-nav ion-button ion-icon")?.name).toBe("oe-checkmark");

        switchNavigationPosition("disabled");
        expect(queryIcon(".old-nav ion-button ion-icon")?.name).toBe("oe-checkmark");

        switchNavigationPosition("bottom");
        expect(queryIcon(".new-nav ion-icon")?.name).toBe("oe-checkmark");
        expect(fixture.nativeElement.querySelector(".new-nav ion-button")).toBeNull();
    });

    it("updates from the new edge and ignores old edge emissions after switching edges", () => {
        const edge1 = DummyConfig.dummyEdge({ edgeId: "edge1" });
        emitCurrentData(edge0, { [SUM_STATE]: 0 });
        switchNavigationPosition("left");
        expect(queryIcon()?.name).toBe("oe-checkmark");

        emitCurrentData(edge1, { [SUM_STATE]: 2 });
        currentEdge.set(edge1);
        renderView();
        expect(queryIcon()?.name).toBe("oe-warning");

        emitCurrentData(edge0, { [SUM_STATE]: 3 });
        fixture.detectChanges();
        expect(queryIcon()?.name).toBe("oe-warning");
    });
});
