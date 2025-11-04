public class App {
    public static void main(String[] args) {

    Course Course1 = new Course ();
    Course1.setCourseCode ("SYSA21");
    Course1.setName ("Introduction to Information Systems");
    Course1.setCredits (30.0);

Course Course2 = new Course ("INFC35", "Decition Support System", 7.5);
Course Course3 = new Course ("SYSB24", "IT Arcitecthure and Software systems", 30.0);
    }

    System.out.println (Course1.getCourseCode());
    System.out.println(Course1.getName());
    System.out.println (Course1.getCredits());

}

}