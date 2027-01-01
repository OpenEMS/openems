import { TestBed } from "@angular/core/testing";
import { CurrentData as EdgeCurrentData } from "src/app/shared/components/edge/currentdata";
import { DummyConfig } from "src/app/shared/components/edge/edgeconfig.spec";
import { ChannelAddress, Edge, Service, Websocket } from "src/app/shared/shared";
import { LiveDataService } from "./livedataservice";

describe("LiveDataService", () => {
    const SUM_STATE = new ChannelAddress("_sum", "State");

    let liveDataService: LiveDataService;
    let edge0: Edge;
    let edge1: Edge;

    const emitCurrentData = (edge: Edge, state: number) =>
        edge.currentData.next(new EdgeCurrentData({ [SUM_STATE.toString()]: state }));
    const getSumState = () => liveDataService.currentValue().allComponents[SUM_STATE.toString()];

    beforeEach(() => {
        TestBed.resetTestingModule();
        edge0 = DummyConfig.dummyEdge({ edgeId: "edge0" });
        edge1 = DummyConfig.dummyEdge({ edgeId: "edge1" });

        TestBed.configureTestingModule({
            providers: [
                LiveDataService,
                { provide: Websocket, useValue: { sendRequest: () => Promise.resolve({ result: { payload: {} } }) } },
                { provide: Service, useValue: { getCurrentEdge: () => Promise.resolve(edge0) } },
            ],
        });

        liveDataService = TestBed.inject(LiveDataService);
    });

    afterEach(() => liveDataService.ngOnDestroy());

    it("switches currentData subscription to the new edge and ignores old edge updates", () => {
        const unsubscribeEdge0 = spyOn(edge0, "unsubscribeFromChannels").and.callThrough();

        emitCurrentData(edge0, 0);
        liveDataService.subscribeChannels([SUM_STATE], edge0, "test");
        expect(getSumState()).toBe(0);

        emitCurrentData(edge1, 2);
        liveDataService.subscribeChannels([SUM_STATE], edge1, "test");
        expect(unsubscribeEdge0).toHaveBeenCalled();
        expect(getSumState()).toBe(2);

        emitCurrentData(edge0, 3);
        expect(getSumState()).toBe(2);
    });

    it("clears values and stops receiving updates after unsubscribe", () => {
        emitCurrentData(edge0, 1);
        liveDataService.subscribeChannels([SUM_STATE], edge0, "test");
        liveDataService.unsubscribeFromChannels([SUM_STATE]);
        expect(getSumState()).toBeUndefined();

        emitCurrentData(edge0, 3);
        expect(getSumState()).toBeUndefined();
    });
});
