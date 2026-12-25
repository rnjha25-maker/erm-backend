package ermorg.erm.dto.response;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import ermorg.erm.model.Category;

import lombok.Data;

@Data
public class CategoryListResponse {

	private long categoryId;
	private String categoryName;
	private int fieldCount;
	private String mappedWithTable;
	private List<CustomFieldResponse> fields = new ArrayList<>();
	
	public CategoryListResponse(Category category){
		this.categoryId = category.getId();
		this.categoryName = category.getCategoryName();
		this.fieldCount = category.getFields().size();
		this.mappedWithTable = category.getMappedWithTable();
		category.getFields().forEach(field -> this.fields.add(new CustomFieldResponse(field)));
		fields.sort(Comparator.comparing(CustomFieldResponse::getFieldOrder,
				Comparator.nullsLast(Comparator.naturalOrder()))
			.thenComparing(CustomFieldResponse::getId, Comparator.nullsLast(Comparator.naturalOrder())));
	}
}
