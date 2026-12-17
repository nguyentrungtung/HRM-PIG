import { useRef, useState, type DragEvent, type RefObject } from 'react';
import type { DragPayload, MoveTarget } from './calendarUtils';

export interface CalendarDragState {
  draggingKey: string | null;
  dropKey: string | null;
  justDraggedRef: RefObject<boolean>;
  startDrag: (payload: DragPayload) => void;
  endDrag: () => void;
  overTarget: (event: DragEvent, targetKey: string) => void;
  leaveContainer: (event: DragEvent<HTMLElement>) => void;
  dropOnTarget: (event: DragEvent, target: MoveTarget) => void;
}

export function useCalendarDrag(
  onMove: (payload: DragPayload, target: MoveTarget) => void,
): CalendarDragState {
  const draggedRef = useRef<DragPayload | null>(null);
  const justDraggedRef = useRef(false);
  const [draggingKey, setDraggingKey] = useState<string | null>(null);
  const [dropKey, setDropKey] = useState<string | null>(null);

  const clearDrag = (): void => {
    draggedRef.current = null;
    setDraggingKey(null);
    setDropKey(null);
    window.setTimeout(() => {
      justDraggedRef.current = false;
    }, 0);
  };

  return {
    draggingKey,
    dropKey,
    justDraggedRef,
    startDrag: (payload) => {
      draggedRef.current = payload;
      justDraggedRef.current = true;
      setDraggingKey(payload.item.occurrenceKey);
    },
    endDrag: clearDrag,
    overTarget: (event, targetKey) => {
      if (!draggedRef.current) {
        return;
      }
      event.preventDefault();
      event.dataTransfer.dropEffect = 'move';
      if (dropKey !== targetKey) {
        setDropKey(targetKey);
      }
    },
    leaveContainer: (event) => {
      const stillInside =
        event.relatedTarget instanceof Node && event.currentTarget.contains(event.relatedTarget);
      if (!stillInside) {
        setDropKey(null);
      }
    },
    dropOnTarget: (event, target) => {
      event.preventDefault();
      const payload = draggedRef.current;
      clearDrag();
      if (payload) {
        onMove(payload, target);
      }
    },
  };
}
