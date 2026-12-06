import { ChangeDetectionStrategy, Component, input, OnDestroy, OnInit } from "@angular/core";
import { ActivatedRoute } from "@angular/router";
import { NavigationService } from "src/app/shared/components/navigation/service/navigation.service";
import { DataService } from "src/app/shared/components/shared/dataservice";
import { ChannelAddress, Edge, Service, Websocket } from "../../../shared/shared";
import { LiveDataService } from "../livedataservice";

@Component({
    selector: EnergymonitorComponent.SELECTOR,
    templateUrl: "./energymonitor.component.html",
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false,
    providers: [{ provide: DataService, useClass: LiveDataService }],
})
export class EnergymonitorComponent implements OnInit, OnDestroy {
    private static readonly SELECTOR = "energymonitor";

    private static readonly CHANNELS = [
        // ESS
        new ChannelAddress("_sum", "EssSoc"),
        new ChannelAddress("_sum", "EssActivePower"),
        new ChannelAddress("_sum", "EssMinDischargePower"),
        new ChannelAddress("_sum", "EssMaxDischargePower"),
        // Grid
        new ChannelAddress("_sum", "GridActivePower"),
        new ChannelAddress("_sum", "GridMinActivePower"),
        new ChannelAddress("_sum", "GridMaxActivePower"),
        new ChannelAddress("_sum", "GridMode"),
        new ChannelAddress("_sum", "GridBuyPrice"),
        // Production
        new ChannelAddress("_sum", "ProductionActivePower"),
        new ChannelAddress("_sum", "ProductionDcActualPower"),
        new ChannelAddress("_sum", "ProductionAcActivePower"),
        new ChannelAddress("_sum", "ProductionMaxActivePower"),
        // Consumption
        new ChannelAddress("_sum", "ConsumptionActivePower"),
        new ChannelAddress("_sum", "ConsumptionMaxActivePower"),
    ];

    public readonly edgeInput = input<Edge | undefined>(undefined);

    protected edge: Edge | null = null;

    constructor(
        private service: Service,
        private websocket: Websocket,
        private route: ActivatedRoute,
        private liveDataService: DataService,
        protected navigationService: NavigationService,
    ) {}

    async ngOnInit() {
        this.edge = this.edgeInput() ?? (await this.service.getCurrentEdge());

        if (this.edge) {
            this.liveDataService.subscribeChannels(EnergymonitorComponent.CHANNELS, this.edge);
        }
    }

    ngOnDestroy() {
        if (this.edge) {
            this.edge.unsubscribeFromChannels(
                EnergymonitorComponent.SELECTOR,
                this.websocket,
                EnergymonitorComponent.CHANNELS,
            );
        }
    }
}
