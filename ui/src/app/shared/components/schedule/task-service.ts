import { inject, Injectable, Signal, signal, WritableSignal } from "@angular/core";
import { TranslateService } from "@ngx-translate/core";
import { ComponentJsonApiRequest } from "src/app/shared/jsonrpc/request/componentJsonApiRequest";
import { DeleteTask } from "src/app/shared/jsonrpc/request/deleteTaskRequest";
import { GetAllTasks } from "src/app/shared/jsonrpc/request/getAllTasks";
import { JsonRpcUtils } from "../../jsonrpc/jsonrpcutils";
import { Service } from "../../service/service";
import { JsCalendar } from "./js-calendar-task";

@Injectable({ providedIn: "root" })
export class TaskService {
    /** Holds all tasks per component ID. */
    private readonly tasksByComponent = new Map<string, WritableSignal<JsCalendar.Task[]>>();

    /** Tracks component IDs for which a fetch has already been initiated. */
    private readonly fetchInitiated = new Set<string>();

    private readonly service = inject(Service);
    private readonly translate = inject(TranslateService);

    /**
     * Gets the tasks signal for a given component.
     *
     * If the signal is empty and no fetch has been initiated yet, a background fetch is triggered automatically. The
     * signal will be updated when the fetch completes.
     *
     * @param componentId The component ID
     * @returns The readonly tasks signal
     */
    public getTasks<Payload extends Record<string, unknown> = Record<string, unknown>>(
        componentId: string,
    ): Signal<JsCalendar.Task<Payload>[]> {
        const tasksSignal = this.getOrCreateSignal(componentId);
        if (tasksSignal().length === 0 && !this.fetchInitiated.has(componentId)) {
            this.fetchInitiated.add(componentId);
            this.fetchTasks<Payload>(componentId).catch(() => {
                this.fetchInitiated.delete(componentId);
            });
        }
        return tasksSignal.asReadonly() as Signal<JsCalendar.Task<Payload>[]>;
    }

    /**
     * Fetches all tasks for a given component from the Edge and updates the signal.
     *
     * @param componentId The component ID
     * @returns The fetched tasks
     */
    public async fetchTasks<Payload extends object>(componentId: string): Promise<JsCalendar.Task<Payload>[]> {
        this.fetchInitiated.add(componentId);
        const edge = this.service.currentEdge();
        if (edge == null) {
            return [];
        }

        const response = await edge.sendRequest<JsCalendar.GetAllTasksResponse>(
            this.service.websocket,
            new ComponentJsonApiRequest({
                componentId,
                payload: new GetAllTasks(),
            }),
        );

        const tasks = response.result.tasks as JsCalendar.Task<Payload>[];
        this.getOrCreateSignal(componentId).set(tasks);
        return tasks;
    }

    /**
     * Adds a task for a given component and updates the signal.
     *
     * @param componentId The component ID
     * @param task The task to add
     */
    public async addTask<Payload extends Record<string, unknown> = Record<string, unknown>>(
        componentId: string,
        task: JsCalendar.Task<Payload>,
    ): Promise<void> {
        const edge = this.service.currentEdge();
        if (edge == null) {
            return;
        }

        await edge.sendRequest(
            this.service.websocket,
            new ComponentJsonApiRequest({
                componentId,
                payload: new JsCalendar.AddTaskRequest({ task }),
            }),
        );

        await this.fetchTasks<Payload>(componentId);
    }

    /**
     * Updates a task for a given component and updates the signal.
     *
     * @param componentId The component ID
     * @param task The task to update
     */
    public async updateTask<Payload extends Record<string, unknown> = Record<string, unknown>>(
        componentId: string,
        task: JsCalendar.Task<Payload>,
    ): Promise<void> {
        const edge = this.service.currentEdge();
        if (edge == null) {
            return;
        }

        await edge.sendRequest(
            this.service.websocket,
            new ComponentJsonApiRequest({
                componentId,
                payload: new JsCalendar.UpdateTaskRequest({ task }),
            }),
        );

        await this.fetchTasks<Payload>(componentId);
    }

    /**
     * Deletes tasks for a given component and updates the signal.
     *
     * @param componentId The component ID
     * @param uids The UIDs of the tasks to delete
     */
    public async deleteTasks<Payload extends Record<string, unknown> = Record<string, unknown>>(
        componentId: string,
        uids: string[],
    ): Promise<void> {
        const edge = this.service.currentEdge();
        if (edge == null || uids.length === 0) {
            return;
        }

        for (const uid of uids) {
            await edge.sendRequest(
                this.service.websocket,
                new ComponentJsonApiRequest({
                    componentId,
                    payload: new DeleteTask.Request({ uid: uid }),
                }),
            );
        }

        await this.fetchTasks<Payload>(componentId);
    }

    /**
     * Deletes a task for a given component and updates the signal.
     *
     * @param componentId The component ID
     * @param uid The UID of the task to delete
     */
    public async deleteTask<Payload extends Record<string, unknown> = Record<string, unknown>>(
        componentId: string,
        uid: string,
    ): Promise<void> {
        const edge = this.service.currentEdge();
        if (edge == null) {
            return;
        }

        const [err] = await JsonRpcUtils.handle(
            edge.sendRequest(
                this.service.websocket,
                new ComponentJsonApiRequest({
                    componentId,
                    payload: new DeleteTask.Request({ uid }),
                }),
            ),
        );

        if (err) {
            this.service.toast(
                this.translate.instant("EDGE.CONFIG.APP.FAIL_UPDATE", { error: err.message || err }),
                "danger",
            );
            return;
        }

        await this.fetchTasks<Payload>(componentId);
    }

    /**
     * Clears the cached tasks for a given component.
     *
     * @param componentId The component ID
     */
    public clearTasks(componentId: string): void {
        this.tasksByComponent.delete(componentId);
        this.fetchInitiated.delete(componentId);
    }

    private getOrCreateSignal(componentId: string): WritableSignal<JsCalendar.Task[]> {
        let tasksSignal = this.tasksByComponent.get(componentId);
        if (tasksSignal == null) {
            tasksSignal = signal<JsCalendar.Task[]>([]);
            this.tasksByComponent.set(componentId, tasksSignal);
        }
        return tasksSignal;
    }
}
