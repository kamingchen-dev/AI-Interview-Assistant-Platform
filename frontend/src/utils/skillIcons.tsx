import type { IconType } from 'react-icons';
import {
  SiOpenjdk,
  SiReact,
  SiPython,
  SiBytedance,
  SiAlibabadotcom,
} from 'react-icons/si';
import {
  TbMathFunction,
  TbTopologyStarRing3,
  TbSparkles,
  TbTestPipe,
  TbRobot,
} from 'react-icons/tb';

/**
 * Skyl ID  real-cocons icon map
 * Priority for brand icons (Si*) and generic categories (Tbler Icons*)
 * Unskilled skill uses emoji returned from the backend as a back-up
 */
const SKILL_ICON_MAP: Record<string, IconType> = {
  'java-backend': SiOpenjdk,
  'frontend': SiReact,
  'python-backend': SiPython,
  'bytedance-backend': SiBytedance,
  'ali-backend': SiAlibabadotcom,
  'algorithm': TbMathFunction,
  'system-design': TbTopologyStarRing3,
  'test-development': TbTestPipe,
  'ai-agent-dev': TbRobot,
  'custom': TbSparkles,
};

/**
 * Fetch corresponding react-icons icon components from skillId
 * returns null to miss, the caller should use the emoji roundback returned
 */
export function getSkillIcon(skillId: string): IconType | null {
  return SKILL_ICON_MAP[skillId] ?? null;
}
