package com.tttn.webthitracnghiem.model;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

public class SaveAiQuestionsRequest {
    private Integer subjectId;
    private String subjectName;
    private Integer classId;
    private List<QuestionItem> questions;

    public String getSubjectName() {
        return subjectName;
    }

    public void setSubjectName(String subjectName) {
        this.subjectName = subjectName;
    }

    public Integer getSubjectId() {
        return subjectId;
    }

    public void setSubjectId(Integer subjectId) {
        this.subjectId = subjectId;
    }

    public Integer getClassId() {
        return classId;
    }

    public void setClassId(Integer classId) {
        this.classId = classId;
    }

    public List<QuestionItem> getQuestions() {
        return questions;
    }

    public void setQuestions(List<QuestionItem> questions) {
        this.questions = questions;
    }

    public static class QuestionItem {
        private String title;
        private String optionA;
        private String optionB;
        private String optionC;
        private String optionD;
        private int ans;
        private int level;
        private JsonNode geometry;
        private int view;
        private String image;
        private boolean figureRequired;

        public JsonNode getGeometry() { return geometry; }
        public void setGeometry(JsonNode geometry) { this.geometry = geometry; }
        public int getView() { return view; }
        public void setView(int view) { this.view = view; }
        public String getImage() { return image; }
        public void setImage(String image) { this.image = image; }
        public boolean isFigureRequired() { return figureRequired; }
        public void setFigureRequired(boolean figureRequired) { this.figureRequired = figureRequired; }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public String getOptionA() {
            return optionA;
        }

        public void setOptionA(String optionA) {
            this.optionA = optionA;
        }

        public String getOptionB() {
            return optionB;
        }

        public void setOptionB(String optionB) {
            this.optionB = optionB;
        }

        public String getOptionC() {
            return optionC;
        }

        public void setOptionC(String optionC) {
            this.optionC = optionC;
        }

        public String getOptionD() {
            return optionD;
        }

        public void setOptionD(String optionD) {
            this.optionD = optionD;
        }

        public int getAns() {
            return ans;
        }

        public void setAns(int ans) {
            this.ans = ans;
        }

        public int getLevel() {
            return level;
        }

        public void setLevel(int level) {
            this.level = level;
        }

        private String questionType;
        private Double maxScore;
        private String sampleAnswer;
        private List<QuestionRubricItem> rubrics;

        public String getQuestionType() {
            return questionType;
        }

        public void setQuestionType(String questionType) {
            this.questionType = questionType;
        }

        public Double getMaxScore() {
            return maxScore;
        }

        public void setMaxScore(Double maxScore) {
            this.maxScore = maxScore;
        }

        public String getSampleAnswer() {
            return sampleAnswer;
        }

        public void setSampleAnswer(String sampleAnswer) {
            this.sampleAnswer = sampleAnswer;
        }

        public List<QuestionRubricItem> getRubrics() {
            return rubrics;
        }

        public void setRubrics(List<QuestionRubricItem> rubrics) {
            this.rubrics = rubrics;
        }
    }
}
