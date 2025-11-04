

public class Course {
    private String courseCode;
    private String name; 
    private Double credits; 

public Course () {

}

public Course (String courseCode, String name, Double credits) { 
this.courseCode = courseCode;
this.name = name;
this.credits = credits; 
}

public String getCourseCode () {
    return this.courseCode;
}

public String getName () {
    return this.name;
}

public Double getCredits () {
    return this.credits;
}

public void setCourseCode (String courseCode) {
    this.courseCode = courseCode;
}

public void setName (String name) {
    this.name = name;
}

public void setCredits (Double credits) {
this.credits = credits; 
}
}