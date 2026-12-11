# F ADMIN — Offline JSON Content Package Contract (Schema v1)

This document defines the authoritative, versioned JSON curriculum package format for **F ADMIN**.

## Core Architectural Rules
- **100% Offline**: No remote URLs (`http://`, `https://`), remote asset downloads, or executable scripts are permitted.
- **Single Unified Curriculum**: No `user_id`, learner profile fields, or personalized progress overrides belong in a package.
- **Stable String Identifiers**: All curriculum entities (`packageId`, `courseId`, `levelId`, `moduleId`, `chapterId`, `lessonId`, `objectiveId`, `contentId`, `exerciseId`, `assessmentId`, `questionId`, `optionId`) must be non-empty unique identifiers.
- **No Unapproved Passing Thresholds**: `passingScorePercent` may only be set (`1..100`) when `isPassingThresholdApproved` is explicitly `true`. Otherwise `passingScorePercent` must be `null` (or omitted) and `isPassingThresholdApproved` must be `false`.
- **Safe Local Assets Only**: Image blocks may reference bundled `drawableName` (`^[a-z][a-z0-9_]*$`) or safe relative `assetPath` (no `..`, leading `/`, or URL schemes).

---

## Top-Level Package Envelope (`schemaVersion = 1`)

```json
{
  "schemaVersion": 1,
  "packageId": "<stable-package-id>",
  "packageKey": "<reverse-dns-or-dot-key>",
  "versionCode": 1,
  "versionName": "1.0.0",
  "minSupportedAppVersion": 1,
  "title": "<English Package Title>",
  "titleFa": "<Persian Package Title>",
  "description": "<English Package Description>",
  "descriptionFa": "<Persian Package Description>",
  "changelog": "<Optional Version Notes>",
  "courses": [
    {
      "courseId": "<stable-course-id>",
      "title": "<English Course Title>",
      "titleFa": "<Persian Course Title>",
      "subtitle": "<English Course Subtitle>",
      "subtitleFa": "<Persian Course Subtitle>",
      "targetAccountTypes": ["personal", "business", "shop", "brand"],
      "iconKey": "school",
      "sortOrder": 1,
      "isPublished": true,
      "levels": [
        {
          "levelId": "<stable-level-id>",
          "levelNumber": 1,
          "title": "<English Level Title>",
          "titleFa": "<Persian Level Title>",
          "description": "<English Level Description>",
          "descriptionFa": "<Persian Level Description>",
          "sortOrder": 1,
          "isActive": true,
          "modules": [
            {
              "moduleId": "<stable-module-id>",
              "title": "<English Module Title>",
              "titleFa": "<Persian Module Title>",
              "summary": "<English Module Summary>",
              "summaryFa": "<Persian Module Summary>",
              "sortOrder": 1,
              "isActive": true,
              "chapters": [
                {
                  "chapterId": "<stable-chapter-id>",
                  "title": "<English Chapter Title>",
                  "titleFa": "<Persian Chapter Title>",
                  "summary": "<English Chapter Summary>",
                  "summaryFa": "<Persian Chapter Summary>",
                  "sortOrder": 1,
                  "isActive": true,
                  "lessons": [
                    {
                      "lessonId": "<stable-lesson-id>",
                      "title": "<English Lesson Title>",
                      "titleFa": "<Persian Lesson Title>",
                      "summary": "<English Lesson Summary>",
                      "summaryFa": "<Persian Lesson Summary>",
                      "estimatedMinutes": 12,
                      "difficulty": "beginner",
                      "sortOrder": 1,
                      "isActive": true,
                      "objectives": [
                        {
                          "objectiveId": "<stable-objective-id>",
                          "statement": "<English Objective>",
                          "statementFa": "<Persian Objective>",
                          "sortOrder": 1
                        }
                      ],
                      "contentBlocks": [
                        {
                          "contentId": "<stable-content-id>",
                          "blockType": "paragraph",
                          "bodyText": "<English Text>",
                          "bodyTextFa": "<Persian Text>",
                          "metadata": {},
                          "sortOrder": 1
                        }
                      ],
                      "practicalExercises": [
                        {
                          "exerciseId": "<stable-exercise-id>",
                          "title": "<English Exercise Title>",
                          "titleFa": "<Persian Exercise Title>",
                          "instructions": "<English Instructions>",
                          "instructionsFa": "<Persian Instructions>",
                          "checklist": ["<Step 1>", "<Step 2>"],
                          "sortOrder": 1
                        }
                      ],
                      "assessment": {
                        "assessmentId": "<stable-lesson-assessment-id>",
                        "assessmentType": "lesson_assessment",
                        "title": "<English Assessment Title>",
                        "titleFa": "<Persian Assessment Title>",
                        "description": "<English Assessment Description>",
                        "descriptionFa": "<Persian Assessment Description>",
                        "feedbackMode": "practice_immediate",
                        "allowQuestionRandomization": true,
                        "passingScorePercent": null,
                        "isPassingThresholdApproved": false,
                        "assessmentVersion": 1,
                        "timeLimitMinutes": null,
                        "sortOrder": 1,
                        "isActive": true,
                        "questions": []
                      }
                    }
                  ],
                  "chapterExam": {
                    "assessmentId": "<stable-chapter-exam-id>",
                    "assessmentType": "chapter_exam",
                    "title": "<English Exam Title>",
                    "titleFa": "<Persian Exam Title>",
                    "description": "<English Exam Description>",
                    "descriptionFa": "<Persian Exam Description>",
                    "feedbackMode": "exam_after_submission",
                    "allowQuestionRandomization": true,
                    "passingScorePercent": null,
                    "isPassingThresholdApproved": false,
                    "assessmentVersion": 1,
                    "timeLimitMinutes": null,
                    "sortOrder": 1,
                    "isActive": true,
                    "questions": []
                  }
                }
              ]
            }
          ]
        }
      ]
    }
  ]
}
```

---

## Supported Content Block Types (`LessonContentBlockParser`)
- Headings: `heading`, `h1`, `h2`, `subheading`, `h3`, `h4` (`metadata.level`, `metadata.title`/`title_fa`)
- Paragraphs: `paragraph`, `text`, `body`, `intro`
- Lists: `unordered_list`, `bullet_list`, `list`, `bullets`, `ordered_list`, `numbered_list` (`metadata.ordered`, `metadata.title`/`title_fa`, `metadata.items`/`items_fa` or newline-delimited body)
- Callouts: `important_note`, `note`, `callout`, `tip`, `warning`, `caution` (`metadata.kind`, `metadata.title`/`title_fa`)
- Quotes: `quote`, `blockquote` (`metadata.attribution`/`attribution_fa`, `metadata.author`/`author_fa`)
- Examples: `example`, `case_study` (`metadata.title`/`title_fa`)
- Steps: `steps`, `step_by_step`, `instructions` (`metadata.title`/`title_fa`, `metadata.steps`/`steps_fa` or newline-delimited body)
- Tables: `table` (`metadata.caption`/`caption_fa`, `metadata.headers`/`headers_fa`, `metadata.rows`/`rows_fa` or pipe-delimited body)
- Offline Visuals: `image`, `asset_image`, `diagram` (`metadata.asset_path`/`assetPath`, `metadata.drawable`/`drawable_name`, `metadata.caption`/`caption_fa`, `metadata.alt`/`alt_text`)

Unsupported block types fail pre-import validation so incomplete or incompatible packages cannot enter Room.

---

## Assessment & Question Rules (`AssessmentValidator`)
- `lesson_assessment`:
  - Exactly **20** questions: **4** `easy`, **6** `medium`, **4** `difficult`, **6** `challenging`.
  - Default `feedbackMode`: `practice_immediate` (or explicit `exam_after_submission`).
- `chapter_exam`:
  - Exactly **30** questions: **6** `easy`, **9** `medium`, **6** `difficult`, **9** `challenging`.
  - Default `feedbackMode`: `exam_after_submission` (or explicit `practice_immediate`).
- Each question:
  - `questionType` = `"single_choice"`
  - Ordered in `easy` -> `medium` -> `difficult` -> `challenging` sequence (`sortOrder`)
  - Exactly **4** answer options (`optionId`, `label`/`labelFa`, `isCorrect`, `sortOrder`)
  - Exactly **1** option with `"isCorrect": true`
  - Every `questionId` and `optionId` must be globally unique within the package.

---

## File Security & Reader Limits
- Maximum package file size: **20 MiB (`20 * 1024 * 1024` bytes)**.
- Encoding: **Strict UTF-8** (malformed UTF-8 byte sequences are rejected).
- Allowed document types: `.json` file extension and/or JSON MIME (`application/json`, `text/json`, `application/vnd.api+json`).
- Accessed strictly via Android **Storage Access Framework (SAF)** `OpenDocument` URIs.
