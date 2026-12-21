import ConfirmDialog from './ConfirmDialog';

export interface DeleteItem {
  id: number;
  name?: string;
  title?: string;
  filename?: string;
  [key: string]: any;
}

export interface DeleteConfirmDialogProps {
  open: boolean;
  item: DeleteItem | null;
  itemType: string; // Like "knowledge base," "dialogue," "Critical history," "Exhibit record."
  loading?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
  customMessage?: React.ReactNode; // Optional custom message content
}

/**
 * Universal Deleting Confirmation Dialogue Component
 * Simplify the use of the de-recognition dialogue box
 */
export default function DeleteConfirmDialog({
  open,
  item,
  itemType,
  loading = false,
  onConfirm,
  onCancel,
  customMessage,
}: DeleteConfirmDialogProps) {
  // Get the name of the project (support name, title, filename, sessionId)
  const getItemName = () => {
    if (!item) return '';
    return item.name || item.title || item.filename || item.sessionId || (item.id ? `ID: ${item.id}` : '');
  };

  // Generate default messages
  const defaultMessage = item
    ? `Are you sure you want to delete it?${itemType}"${getItemName()}"Is that so? It can't be restored after deletion.`
    : '';

  return (
    <ConfirmDialog
      open={open}
      title={`Delete${itemType}`}
      message={customMessage || defaultMessage}
      confirmText="Confirm Delete"
      cancelText="Cancel"
      confirmVariant="danger"
      loading={loading}
      onConfirm={onConfirm}
      onCancel={onCancel}
    />
  );
}
