import BatchUploadPage from '../components/batch-upload/BatchUploadPage';
import { resumeUploadAdapter } from '../api/batchUpload';
import { RESUME_FILE_POLICY } from '../utils/batchUpload';

export default function UploadPage({ onBack }: { onBack: () => void }) {
  return <BatchUploadPage
    entityLabel="Resume"
    policy={RESUME_FILE_POLICY}
    adapter={resumeUploadAdapter}
    backLabel="Back to the CV library"
    onBack={onBack}
  />;
}
