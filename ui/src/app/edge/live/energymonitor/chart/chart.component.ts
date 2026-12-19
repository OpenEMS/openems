// @ts-strict-ignore
import { ChangeDetectionStrategy, Component, ElementRef, inject, Input, input, OnDestroy, OnInit, ViewChild, } from "@angular/core";
import { fromEvent, Subject } from "rxjs";
import { debounceTime, delay, takeUntil } from "rxjs/operators";
import { NavigationService } from "src/app/shared/components/navigation/service/navigation.service";
import { Edge, Service } from "src/app/shared/shared";
import { StringUtils } from "src/app/shared/utils/string/string.utils";
import { CurrentData } from "../../../../shared/components/edge/currentdata";
import { ConsumptionSectionComponent } from "./section/consumption.component";
import { GridSectionComponent } from "./section/grid.component";
import { ProductionSectionComponent } from "./section/production.component";
import { StorageSectionComponent } from "./section/storage.component";

@Component({
    selector: "energymonitor-chart",
    templateUrl: "./chart.component.html",
    styleUrls: ["./chart.component.scss"],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false,
})
export class EnergymonitorChartComponent implements OnInit, OnDestroy {
    @ViewChild(ConsumptionSectionComponent, { static: true })
    public consumptionSection: ConsumptionSectionComponent;

    @ViewChild(GridSectionComponent, { static: true })
    public gridSection: GridSectionComponent;

    @ViewChild(ProductionSectionComponent, { static: true })
    public productionSection: ProductionSectionComponent;

    @ViewChild(StorageSectionComponent, { static: true })
    public storageSection: StorageSectionComponent;

    @ViewChild("energymonitorChart", { static: true })
    private chartDiv: ElementRef;

    public translation: string;
    public width: number;
    public height: number;
    public gridMode: number;

    public readonly spinnerId = "energymonitor";

    public readonly edgeInput = input<Edge>();
    protected navigationService = inject(NavigationService);

    private ngUnsubscribe: Subject<void> = new Subject<void>();

    constructor(private service: Service) {}
    @Input()
    set currentData(currentData: CurrentData) {
        this.service.stopSpinner(this.spinnerId);
        this.updateCurrentData(currentData);
    }

    async ngOnInit() {
        this.service.startSpinner(this.spinnerId);
        // make sure chart is redrawn in the beginning and on window resize
        setTimeout(() => this.updateOnWindowResize(), 100);
        const source = fromEvent(window, "resize", null, null);
        source.pipe(takeUntil(this.ngUnsubscribe), debounceTime(200), delay(100)).subscribe((e) => {
            this.updateOnWindowResize();
        });

        if (this.edgeInput()) {
            const config = await this.edgeInput().getFirstValidConfig(this.service.websocket);
            [this.consumptionSection, this.gridSection, this.productionSection, this.storageSection].forEach((el) => {
                el.isEnabled = StringUtils.isInArr(el.widgetClass, config.widgets.classes);
            });
        }
    }

    ngOnDestroy() {
        this.ngUnsubscribe.next();
        this.ngUnsubscribe.complete();
    }

    /** This method is called on every change of values. */
    updateCurrentData(currentData: CurrentData) {
        /*
         * Set values for energy monitor
         */
        const summary = currentData.summary;
        [this.consumptionSection, this.gridSection, this.productionSection, this.storageSection]
            .filter((section) => section != null)
            .forEach((section) => {
                section.updateCurrentData(summary);
            });
    }

    /** This method is called on every change of resolution of the browser window. */
    private updateOnWindowResize(): void {
        let size = 300;
        if (this.chartDiv.nativeElement.offsetParent) {
            size = this.chartDiv.nativeElement.offsetParent.offsetWidth - 30;
        }
        if (size > window.innerHeight) {
            size = window.innerHeight;
        }
        this.height = this.width = size;
        this.translation = `translate(${this.width / 2}, ${this.height / 2})`;
        const outerRadius = Math.min(this.width, this.height) / 2;
        const innerRadius = outerRadius - outerRadius * 0.1378;
        const arcInnerRadius = outerRadius - outerRadius * 0.08;
        // All sections from update() in section
        [this.consumptionSection, this.gridSection, this.productionSection, this.storageSection]
            .filter((section) => section != null)
            .forEach((section) => {
                section.updateOnWindowResize(outerRadius, innerRadius, arcInnerRadius, this.height, this.width);
            });
    }
}
