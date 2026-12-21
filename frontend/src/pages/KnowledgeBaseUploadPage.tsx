import BatchUploadPage from '../components/batch-upload/BatchUploadPage';
import { knowledgeBaseUploadAdapter } from '../api/batchUpload';
import { KNOWLEDGE_BASE_FILE_POLICY } from '../utils/batchUpload';

export default function KnowledgeBaseUploadPage({ onBack }: { onBack: () => void }) {
  return <BatchUploadPage
    entityLabel="Knowledge Base"
    policy={KNOWLEDGE_BASE_FILE_POLICY}
    adapter={knowledgeBaseUploadAdapter}
    customNamePlaceholder="Knowledge bank name (optional, default file name)"
    backLabel="Returns the knowledge base"
    onBack={onBack}
  />;
}
